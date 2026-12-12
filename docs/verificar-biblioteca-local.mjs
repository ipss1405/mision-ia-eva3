import assert from 'node:assert/strict';
import {readFile, writeFile} from 'node:fs/promises';

const base = 'http://127.0.0.1:18089';
const stateFile = 'target/biblioteca-local-punto31/apunte-verificado.txt';
const autora = 'punto31-autora@example.test';
const ajena = 'punto31-ajena@example.test';
const clave = 'EVA3-apunte-prueba-31';
const claveAjena = 'EVA3-cuenta-ajena-31';
const datos = {titulo: 'Biblioteca local prueba', contenido: 'Contenido inicial sintético', categoria: 'VERIFICACION_INFORMACION'};
const editado = {...datos, titulo: 'Biblioteca local editada', contenido: 'Contenido confirmado tras reinicio'};

function sesion() {
    let cookie;
    return async (path, options = {}) => {
        const headers = new Headers(options.headers);
        if (cookie) headers.set('Cookie', cookie);
        const r = await fetch(base + path, {...options, headers, redirect: 'manual'});
        for (const item of r.headers.getSetCookie()) {
            if (item.startsWith('JSESSIONID=')) cookie = item.split(';')[0];
        }
        return r;
    };
}
async function enviar(usar, ruta, formulario, campos = {}) {
    const vista = await usar(formulario);
    assert.equal(vista.status, 200, formulario);
    const csrf = (await vista.text()).match(/name="_csrf" value="([^"]+)"/)?.[1];
    assert.ok(csrf, formulario + ' sin CSRF');
    const r = await usar(ruta, {method: 'POST', body: new URLSearchParams({...campos, _csrf: csrf})});
    assert.equal(r.status, 302, ruta);
    return new URL(r.headers.get('location'), base).pathname;
}
async function registrar(usar, correo, password) {
    const ruta = await enviar(usar, '/registro', '/registro',
        {nombre: 'Explorador sintético', correo, clave: password, confirmacion: password});
    assert.equal(ruta, '/login');
}
async function iniciar(usar, correo, password) {
    assert.equal(await enviar(usar, '/login', '/login', {correo, password}), '/sesion');
}
async function ver(usar, ruta, texto) {
    const r = await usar(ruta);
    assert.equal(r.status, 200, ruta);
    assert.ok((await r.text()).includes(texto), ruta + ' no contiene el valor esperado');
}

const primero = sesion();
switch (process.argv[2]) {
    case 'crear': {
        const segundo = sesion();
        await registrar(primero, autora, clave);
        await registrar(segundo, ajena, claveAjena);
        await iniciar(primero, autora, clave);
        await iniciar(segundo, ajena, claveAjena);
        const detalle = await enviar(primero, '/biblioteca', '/biblioteca/nuevo', datos);
        assert.match(detalle, /^\/biblioteca\/[a-f0-9]{24}$/);
        await ver(primero, detalle, datos.contenido);
        assert.equal((await segundo(detalle)).status, 404);
        assert.equal(await enviar(primero, detalle + '/editar', detalle + '/editar', editado), detalle);
        await ver(primero, detalle, editado.contenido);
        await enviar(primero, detalle + '/archivar', detalle);
        await ver(primero, '/biblioteca?archivado=true', editado.titulo);
        await writeFile(stateFile, detalle);
        console.log('Creación, consulta, edición, privacidad y archivado verificados.');
        break;
    }
    case 'reinicio': {
        await iniciar(primero, autora, clave);
        const detalle = await readFile(stateFile, 'utf8');
        await ver(primero, '/biblioteca?archivado=true', editado.titulo);
        await ver(primero, detalle, editado.contenido);
        await enviar(primero, detalle + '/recuperar', detalle);
        await ver(primero, '/biblioteca', editado.titulo);
        console.log('Después de reiniciar, el apunte conservó sus cambios y se recuperó.');
        break;
    }
    case 'identidad':
        await iniciar(primero, autora, claveAjena);
        assert.equal((await primero('/biblioteca')).status, 403);
        assert.equal((await primero(await readFile(stateFile, 'utf8'))).status, 403);
        console.log('Mismo ID y correo con otro hash BCrypt: Biblioteca rechazó el acceso.');
        break;
    default:
        throw new Error('Fase inválida');
}

