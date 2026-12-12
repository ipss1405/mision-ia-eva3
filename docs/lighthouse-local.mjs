import {createRequire} from 'node:module';
import {mkdir, writeFile} from 'node:fs/promises';
import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';

const require = createRequire(resolve('target/lighthouse-tools/package.json'));
const {default: lighthouse} = await import(pathToFileURL(require.resolve('lighthouse')));
const {default: puppeteer} = await import(pathToFileURL(require.resolve('puppeteer-core')));
const origin = 'http://127.0.0.1:18087';
const output = 'docs/evidencias/27-lighthouse-despues';
const edge = process.env.EVA3_CHROME_PATH;
const password = process.env.EVA3_LIGHTHOUSE_DEMO_PASSWORD;
if (!edge || !password) throw new Error('Ejecuta la auditoría con el entorno local aislado.');
await mkdir(output, {recursive: true});

const browser = await puppeteer.launch({
    executablePath: edge, headless: true,
    args: ['--disable-background-networking', '--no-first-run']
});

function session() {
    let cookie = '';
    return {
        cookie: () => cookie,
        async request(path, options = {}) {
            const headers = new Headers(options.headers);
            if (cookie) headers.set('Cookie', cookie);
            const response = await fetch(origin + path, {...options, headers, redirect: 'manual'});
            for (const header of response.headers.getSetCookie()) {
                if (header.startsWith('JSESSIONID=')) cookie = header.split(';')[0];
            }
            return response;
        }
    };
}

async function form(client, path, fields) {
    const page = await client.request(path);
    const token = (await page.text()).match(/name="_csrf" value="([^"]+)"/)?.[1];
    if (!token) throw new Error('Formulario sin token CSRF en ' + path);
    const response = await client.request(path, {
        method: 'POST', body: new URLSearchParams({...fields, _csrf: token})
    });
    const destination = response.headers.get('location');
    if (response.status !== 302 || !destination || new URL(destination, origin).searchParams.has('error')) {
        throw new Error('Falló el formulario local ' + path + ' (' + response.status + ')');
    }
}

async function completeDiagnosis(client) {
    const page = await client.request('/diagnostico');
    const token = (await page.text()).match(/name="csrf-token" content="([^"]+)"/)?.[1];
    if (!token) throw new Error('Diagnóstico sin CSRF.');
    const headers = {'X-CSRF-TOKEN': token, 'Content-Type': 'application/json'};
    const response = await client.request('/api/intentos', {method: 'POST', headers});
    if (!response.ok) throw new Error('No se creó el intento sintético.');
    const {intentoId, desafios} = await response.json();
    if (desafios.length !== 8) throw new Error('Se esperaban ocho misiones locales.');
    for (const {orden} of desafios) {
        const answer = await client.request('/api/intentos/' + intentoId + '/respuestas', {
            method: 'POST', headers, body: JSON.stringify({ordenDesafio: orden, opcionSeleccionada: 'A'})
        });
        if (!answer.ok) throw new Error('Respuesta local rechazada (' + answer.status + ').');
    }
    const result = await client.request('/api/intentos/' + intentoId + '/resultado');
    if (!result.ok) throw new Error('El diagnóstico sintético no se completó.');
    return '/perfil?diagnostico=' + intentoId;
}

async function audit(name, path, heading, client) {
    const context = browser.defaultBrowserContext();
    const priorSessions = (await context.cookies()).filter(cookie => cookie.name === 'JSESSIONID');
    if (priorSessions.length) await context.deleteCookie(...priorSessions);
    if (client) {
        const response = await client.request(path);
        if (response.status !== 200 || !(await response.text()).includes(heading)) {
            throw new Error('La sesión no resolvió la pantalla ' + name);
        }
        await context.setCookie({name: 'JSESSIONID', value: client.cookie().slice('JSESSIONID='.length),
            domain: '127.0.0.1', path: '/', httpOnly: true});
    }
    const target = origin + path;
    const result = await lighthouse(target, {
        port: Number(new URL(browser.wsEndpoint()).port),
        disableStorageReset: true, logLevel: 'error', output: ['html', 'json'],
        onlyCategories: ['performance', 'accessibility', 'best-practices', 'seo']
    });
    const lhr = result.lhr;
    const final = new URL(lhr.finalDisplayedUrl || lhr.finalUrl);
    if (lhr.runtimeError || final.pathname !== new URL(target).pathname ||
        (client && final.pathname === '/login')) throw new Error('Lighthouse no midió ' + name);
    await Promise.all([
        writeFile(output + '/' + name + '.html', result.report[0]),
        writeFile(output + '/' + name + '.json', result.report[1])
    ]);
    const responsive = [];
    const page = await context.newPage();
    try {
        for (const width of [320, 375, 768, 1366]) {
            await page.setViewport({width, height: 900});
            const response = await page.goto(target, {waitUntil: 'networkidle0'});
            if (response.status() !== 200 || new URL(page.url()).pathname !== final.pathname) {
                throw new Error('Ruta responsiva incorrecta en ' + name);
            }
            const size = await page.evaluate(() => ({
                viewport: window.innerWidth,
                document: document.documentElement.scrollWidth
            }));
            responsive.push({width, overflow: Math.max(0, size.document - size.viewport)});
        }
    } finally {
        await page.close();
    }
    const summary = {
        name, path, final: final.pathname + final.search,
        scores: Object.fromEntries(Object.entries(lhr.categories).map(([key, category]) =>
            [key, Math.round(category.score * 100)])), responsive
    };
    console.log(JSON.stringify(summary));
    return summary;
}

try {
    const student = session();
    const author = 'lighthouse-estudiante@example.test';
    await form(student, '/registro', {nombre: 'Estudiante sintético', correo: author,
        clave: password, confirmacion: password});
    await form(student, '/login', {correo: author, password});
    const teacher = session();
    await form(teacher, '/login', {correo: 'lighthouse-docente@example.test', password});
    const checks = [];
    checks.push(await audit('01-portada', '/', 'Misión IA'));
    checks.push(await audit('02-login', '/login', 'CONTROL DE ACCESO'));
    checks.push(await audit('03-campus', '/ruta?vista=campus', 'Campus educativo', student));
    checks.push(await audit('04-diagnostico', '/diagnostico', 'Misión IA', student));
    const resultPath = await completeDiagnosis(student);
    checks.push(await audit('05-resultados', resultPath, 'Tu perfil inicial', student));
    checks.push(await audit('06-biblioteca', '/biblioteca', 'Biblioteca digital', student));
    checks.push(await audit('07-panel-docente', '/admin/resumen', 'Centro de control docente', teacher));
    await writeFile(output + '/resumen.json', JSON.stringify(checks, null, 2) + '\n');
} finally {
    await browser.close();
}
