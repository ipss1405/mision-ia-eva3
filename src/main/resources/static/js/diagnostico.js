const misionCard = document.querySelector(".mision-card");
const mensajeGuardianDiagnostico = document.getElementById("mensajeGuardianDiagnostico");

const MENSAJES_GUARDIANES = {
    pixel: [
        "¡La curiosidad abre caminos!",
        "Cada misión trae algo por descubrir.",
        "¡Qué bien se siente explorar!",
        "Hay muchas formas de aprender.",
        "La curiosidad te acompaña.",
        "¡Sigamos descubriendo cosas nuevas!",
        "El mundo está lleno de sorpresas.",
        "¡Aún queda mucho por explorar!"
    ],
    lumi: [
        "Tómate tu tiempo. Estoy contigo.",
        "Confía en tu propio ritmo.",
        "Una pausa también cuenta.",
        "Respira. Puedes seguir con calma.",
        "Date un momento para pensar.",
        "Confía en lo que vas aprendiendo.",
        "Sigue a tu ritmo. Aquí estoy.",
        "Disfruta el camino que recorriste."
    ],
    chispa: [
        "¡Vamos! El primer paso ya cuenta.",
        "¡Ese entusiasmo te lleva lejos!",
        "¡Sigue! Cada intento suma experiencia.",
        "¡Un reto más, una oportunidad más!",
        "¡Ese es el espíritu de la aventura!",
        "¡Ánimo! Lo importante es seguir.",
        "¡Mira todo lo que ya avanzaste!",
        "¡Celebra haber llegado hasta aquí!"
    ]
};


function cerrarMensajeGuardianDiagnostico() {
    misionCard.querySelector('.guardian-diagnostico[aria-expanded="true"]')?.setAttribute("aria-expanded", "false");
    mensajeGuardianDiagnostico.hidden = true;
}

misionCard.addEventListener("click", evento => {
    const guardian = evento.target.closest(".guardian-diagnostico");
    if (!guardian) {
        return;
    }

    const mostrar = guardian.getAttribute("aria-expanded") === "false";
    cerrarMensajeGuardianDiagnostico();
    if (mostrar) {
        guardian.setAttribute("aria-expanded", "true");
        guardian.parentElement.append(mensajeGuardianDiagnostico);
        mensajeGuardianDiagnostico.hidden = false;
        const frases = MENSAJES_GUARDIANES[guardian.dataset.guardian];
        mensajeGuardianDiagnostico.textContent = frases[desafioActual % frases.length];
    }
});

const misionIntroduccion = misionCard.querySelector(".mision-introduccion");
const misionAcompanamiento = misionCard.querySelector(".mision-acompanamiento");
const misionContenido = misionCard.querySelector(".mision-contenido");
const misionPanel = document.querySelector(".mision-panel");
const veloDiagnostico = document.querySelector(".diagnostico-velo");
const progresoDiagnostico = document.getElementById("progresoDiagnostico");
const mensajeNia = document.querySelector(".nia-message");
const btnEscucharNia = document.getElementById("btnEscucharNia");
const cabeceraCsrf = document.querySelector('meta[name="csrf-header"]').content;
const tokenCsrf = document.querySelector('meta[name="csrf-token"]').content;
const GUARDIANES = ["Pixel", "Lumi", "Chispa"];
let intentoId;
let marcador;
let seleccionPendiente = null;
let guardandoRespuesta = false;

// El orden fija el formato visual y la referencia metodológica del perfil.
const PRESENTACION_POR_ORDEN = [
    { tipo: "decision", icono: "⚠" },
    { tipo: "decision", icono: "🔎" },
    { tipo: "duelo", icono: "⚔️" },
    { tipo: "fuentes", icono: "🔗" },
    { tipo: "alucinacion", icono: "🕵️" },
    { tipo: "resumen", icono: "📝" },
    { tipo: "prompt", icono: "💬" },
    { tipo: "ruta", icono: "🚀" }
];

const PRESENTACION_GENERAL = { tipo: "decision", icono: "✦" };
let desafios = [];
let desafioActual = 0;
let misionEnJuego = 0;
const respuestas = [];

function textoSeguro(texto) {
    const entidades = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" };
    return texto.replace(/[&<>"']/g, (caracter) => entidades[caracter]);
}

function adaptarDesafio(datos, indice) {
    const presentacion = PRESENTACION_POR_ORDEN[datos.orden - 1] ?? PRESENTACION_GENERAL;
    if (!Number.isInteger(datos.orden) || datos.orden < 1 ||
        typeof datos.titulo !== "string" || !datos.titulo.trim() ||
        typeof datos.enunciado !== "string" || !datos.enunciado.trim() ||
        !Array.isArray(datos.opciones) || datos.opciones.length < 2 || datos.opciones.length > 4 ||
        datos.opciones.some(({ id, texto }) => typeof id !== "string" || !/^[A-D]$/.test(id) ||
            typeof texto !== "string" || !texto.trim())) {
        throw new Error(`Datos inválidos para la misión ${indice + 1}.`);
    }

    const ids = new Set(datos.opciones.map(({ id }) => id));
    if (ids.size !== datos.opciones.length || !ids.has("A") || !ids.has("B") ||
        (presentacion.tipo === "alucinacion" && ids.size !== 4)) {
        throw new Error(`Alternativas inválidas para la misión ${datos.orden}.`);
    }

    const parrafos = datos.enunciado.trim().split(/\r?\n(?:[ \t]*\r?\n)+/).map((parrafo) => parrafo.trim());
    let original;
    let resumen;
    const consigna = parrafos.filter((parrafo) => {
        if (presentacion.tipo === "resumen" && parrafo.startsWith("Texto original:")) {
            original ||= parrafo.slice("Texto original:".length).trim();
            return false;
        }
        if (presentacion.tipo === "resumen" && parrafo.startsWith("Resumen de IA:")) {
            resumen ||= parrafo.slice("Resumen de IA:".length).trim();
            return false;
        }
        return true;
    });
    if (presentacion.tipo === "resumen" && (!original || !resumen)) {
        throw new Error(`Falta el contenido de la misión ${datos.orden}.`);
    }

    const [titulo = datos.titulo, ...resto] = consigna;
    const pregunta = resto.pop() ?? "";
    const citas = resto.map((parrafo) => {
        const separador = parrafo.indexOf(": ");
        return separador > 0
            ? { fuente: textoSeguro(parrafo.slice(0, separador)), texto: textoSeguro(parrafo.slice(separador + 2)) }
            : { texto: textoSeguro(parrafo) };
    });

    return {
        ...presentacion,
        orden: datos.orden,
        numero: indice + 1,
        etiqueta: textoSeguro(datos.titulo),
        titulo: textoSeguro(titulo),
        pregunta: textoSeguro(pregunta),
        citas,
        original: textoSeguro(original ?? ""),
        resumen: textoSeguro(resumen ?? ""),
        opciones: datos.opciones.map(({ id, texto }) => {
            const esFragmento = presentacion.tipo === "alucinacion";
            const separador = esFragmento ? -1 : texto.indexOf(" - ");
            return {
                id,
                titulo: textoSeguro(separador < 0 ? texto : texto.slice(0, separador)),
                texto: textoSeguro(separador < 0 ? (esFragmento ? texto : "") : texto.slice(separador + 3))
            };
        })
    };
}

const estaciones = { A: "Alfa", B: "Beta", C: "Gamma", D: "Delta" };

function crearOpciones(desafio) {
    return desafio.opciones.map(opcion => {
        const esFragmento = desafio.tipo === "alucinacion";
        return `
            <button type="button" class="accion-card estacion-opcion" data-respuesta="${opcion.id}" aria-pressed="false">
                <span class="estacion-distintivo">
                    <span class="estacion-cristal"><span>${opcion.id}</span></span>
                    <span>Estación ${estaciones[opcion.id]}</span>
                </span>
                ${esFragmento ? "" : `<strong>${opcion.titulo}</strong>`}
                ${opcion.texto ? `<span class="estacion-texto">${opcion.texto}</span>` : ""}
            </button>`;
    }).join("");
}

function crearContextoMision(desafio) {
    if (desafio.tipo !== "resumen") return "";
    return `
        <section class="comparacion-resumen">
            <div class="texto-comparacion"><span class="comparacion-etiqueta">Necesidades de compra</span><p>${desafio.original}</p></div>
            <div class="texto-comparacion"><span class="comparacion-etiqueta">Recomendación de IA</span><p>${desafio.resumen}</p></div>
        </section>`;
}

function actualizarMarcador() {
    document.querySelector("#puntajeDiagnostico").textContent = marcador.puntaje;
    document.querySelector("#rachaDiagnostico").textContent = "x" + marcador.racha;
}

function mostrarProgreso(numeroActual) {
    const total = desafios.length;
    const completadas = marcador.respondidas;
    document.getElementById("misionActualDiagnostico").textContent = `${numeroActual} / ${total}`;
    document.getElementById("avanceMisiones").textContent = `${completadas} de ${total} respondidas`;
    document.getElementById("porcentajeDiagnostico").textContent = `${marcador.porcentaje} %`;

    const barra = document.getElementById("barraDiagnostico");
    barra.max = total;
    barra.value = completadas;

    if (progresoDiagnostico.childElementCount !== total) {
        progresoDiagnostico.toggleAttribute("data-ruta-extensa", total > 8);
        progresoDiagnostico.replaceChildren(...desafios.map(({ numero }) => {
            const nodo = document.createElement("button");
            nodo.type = "button";
            nodo.setAttribute("aria-label", `Misión ${numero}`);
            nodo.addEventListener("click", () => {
                const indice = numero - 1;
                if (respuestas[indice] !== null && indice !== desafioActual) {
                    desafioActual = indice;
                    mostrarDesafio(true);
                }
            });
            nodo.className = "mision-nodo";
            nodo.textContent = numero;
            return nodo;
        }));
    }
    desafios.forEach(({ numero }, indice) => {
        const nodo = progresoDiagnostico.children[indice];
        const respondida = respuestas[indice] !== null;
        nodo.disabled = guardandoRespuesta || !respondida;
        nodo.classList.toggle("es-completada", respondida);
        nodo.classList.toggle("es-actual", numero === numeroActual);
        if (numero === numeroActual) {
            nodo.setAttribute("aria-current", "step");
        } else {
            nodo.removeAttribute("aria-current");
        }
    });

    const actual = progresoDiagnostico.children[numeroActual - 1];
    const inicioVisible = progresoDiagnostico.scrollTop;
    const finVisible = inicioVisible + progresoDiagnostico.clientHeight;
    const finActual = actual.offsetTop + actual.offsetHeight;
    if (actual.offsetTop < inicioVisible) {
        progresoDiagnostico.scrollTop = actual.offsetTop;
    } else if (finActual > finVisible) {
        progresoDiagnostico.scrollTop = finActual - progresoDiagnostico.clientHeight + 2;
    }
}

function animarMision() {
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
        return;
    }

    const transicion = { duration: 300, easing: "cubic-bezier(.2,.7,.2,1)" };
    misionPanel.getAnimations().forEach((animacion) => animacion.cancel());
    misionPanel.animate([
        { opacity: 0.68, transform: "translateY(10px) scale(.99)" },
        { opacity: 1, transform: "translateY(0) scale(1)" }
    ], transicion);
    veloDiagnostico.getAnimations().forEach((animacion) => animacion.cancel());
    veloDiagnostico.animate([{ opacity: 0 }, { opacity: 1 }], transicion);
}

let miniSplash;
let temporizadorMiniSplash;

function cerrarMiniSplash(devolverFoco = false) {
    if (!miniSplash) {
        return;
    }

    clearTimeout(temporizadorMiniSplash);
    const focoEnCierre = miniSplash.contains(document.activeElement);
    miniSplash.remove();
    miniSplash = null;
    if (devolverFoco && focoEnCierre) {
        document.getElementById("feedbackDiagnostico").focus({ preventScroll: true });
    }
}

function mostrarMiniSplash(desafio, { correcta: acierto, puntos }) {
    const guardian = GUARDIANES[(desafio.numero - 1) % GUARDIANES.length];
    const titulo = acierto ? "¡MISIÓN SUPERADA!" : "¡Ánimo!";
    const mensaje = acierto
        ? `<p class="mision-splash-puntos">¡Ganaste ${puntos} puntos!</p><p>¡Excelente decisión!</p>`
        : "<p>Esta vez no sumaste puntos, pero aprendiste algo nuevo. ¡Sigamos!</p>";

    miniSplash = document.createElement("div");
    miniSplash.className = acierto ? "mision-splash es-celebracion" : "mision-splash";
    miniSplash.innerHTML = `
        <div class="mision-splash-panel">
            <button type="button" class="mision-splash-cierre" aria-label="Cerrar aviso de respuesta">×</button>
            <img src="/img/${guardian.toLowerCase()}.webp" alt="" width="105" height="105">
            <div role="status">
                <strong>${titulo}</strong>
                ${mensaje}
            </div>
        </div>
    `;
    miniSplash.querySelector("button").addEventListener("click", () => cerrarMiniSplash(true));
    document.body.append(miniSplash);
    temporizadorMiniSplash = setTimeout(() => cerrarMiniSplash(true), 3500);
}

function mostrarDesafio(enfocar = false) {
    cerrarMiniSplash();
    const desafio = desafios[desafioActual];
    cerrarMensajeGuardianDiagnostico();
    misionAcompanamiento.append(mensajeGuardianDiagnostico);
    const revisando = desafioActual !== misionEnJuego;
    const esUltimo = desafio.numero === desafios.length;
    seleccionPendiente = null;

    document.getElementById("nombreMisionDiagnostico").innerHTML = desafio.etiqueta;
    misionIntroduccion.innerHTML = `
        <div class="mision-situacion">
            <span class="mision-icono">${desafio.icono}</span>
            <div class="diagnostico-consigna">
                ${revisando ? '<p class="mision-etiqueta">Solo lectura</p>' : ""}
                <h2 id="tituloMision" tabindex="-1">${desafio.titulo}</h2>
                ${desafio.citas.map(({ fuente, texto }) =>
                    fuente ? `<p><strong>${fuente}</strong> · «${texto}»</p>` : `<p>${texto}</p>`
                ).join("")}
                ${desafio.pregunta ? `<p>${desafio.pregunta}</p>` : ""}
                ${crearContextoMision(desafio)}
            </div>
        </div>

    `;

    misionIntroduccion.append(misionAcompanamiento);

    misionContenido.innerHTML = `
        <div class="acciones-grid estaciones-respuesta" role="group" aria-label="Alternativas">
            ${crearOpciones(desafio)}
        </div>
        <div class="mision-continuar">
            <button type="button" class="btn-primary consola-accion" id="btnContinuar" disabled>Confirmar</button>
        </div>
        <div class="mision-desenlace" hidden>
            <div class="diagnostico-feedback" id="feedbackDiagnostico" tabindex="-1"></div>
            <p id="avisoIntento" role="status" hidden></p>
        </div>
    `;

    const tarjetas = misionCard.querySelectorAll(".accion-card");
    const btnContinuar = document.getElementById("btnContinuar");
    const feedback = document.getElementById("feedbackDiagnostico");
    const desenlace = misionContenido.querySelector(".mision-desenlace");

    function mostrarRespuesta(respuesta, enfocarFeedback) {
        const { correcta: acierto, opcionCorrecta, opcionSeleccionada, puntos, racha } = respuesta;
        const titulo = acierto ? "✓ Respuesta correcta" : "⚠ Respuesta incorrecta";
        const resultado = acierto ? `+${puntos} puntos · Racha x${racha}` : "Racha x0";
        const explicacion = textoSeguro(respuesta.explicacion ?? "El intento histórico conserva tu selección y su evaluación.");

        feedback.classList.add(acierto ? "es-acierto" : "es-error");
        feedback.innerHTML = `
            <div class="mision-resultado"><strong>${titulo}</strong><span>${revisando ? "Respuesta guardada" : resultado}</span></div>
            <p>${explicacion}</p>
        `;
        cambiarEstadoNia(desafio.orden, acierto);
        mensajeNia.innerHTML = "<strong>NIA</strong>";

        tarjetas.forEach((tarjeta) => {
            tarjeta.disabled = true;
            const opcion = tarjeta.dataset.respuesta;
            tarjeta.setAttribute("aria-pressed", String(opcion === opcionSeleccionada));
            if (opcion === opcionSeleccionada) {
                tarjeta.classList.add("seleccionada");
            }
            if (opcion === opcionCorrecta || (acierto && opcion === opcionSeleccionada)) {
                tarjeta.classList.add("opcion-correcta");
                tarjeta.insertAdjacentHTML("beforeend", '<small class="mision-distintivo"><span aria-hidden="true">✓</span> Opción correcta</small>');
            } else if (opcion === opcionSeleccionada) {
                tarjeta.classList.add("opcion-elegida-error");
                tarjeta.insertAdjacentHTML("beforeend", '<small class="mision-distintivo">Tu respuesta · Incorrecta</small>');
            }
        });
        btnContinuar.disabled = false;
        btnContinuar.dataset.estado = "confirmada";
        btnContinuar.textContent = revisando ? "Volver a mi misión" : esUltimo ? "Ver resultados" : "Continuar";
        desenlace.hidden = false;

        if (enfocarFeedback) {
            feedback.focus();
        }
    }

    const respuestaGuardada = respuestas[desafioActual];
    if (respuestaGuardada !== null) {
        mostrarRespuesta(respuestaGuardada, false);
    } else {
        cambiarEstadoNia(desafio.orden);
        mensajeNia.innerHTML = `<strong>NIA</strong><p>Lee la actividad antes de responder.</p>`;
        tarjetas.forEach((tarjeta) => {
            tarjeta.addEventListener("click", () => {
                if (respuestas[desafioActual] !== null) {
                    return;
                }

                seleccionPendiente = tarjeta.dataset.respuesta;
                tarjetas.forEach(estacion => {
                    estacion.setAttribute("aria-pressed", String(estacion === tarjeta));
                });
                btnContinuar.disabled = false;
            });
        });
    }

    btnContinuar.addEventListener("click", async () => {
        if (revisando) {
            desafioActual = misionEnJuego;
            mostrarDesafio(true);
            return;
        }
        if (respuestas[desafioActual] === null) {
            if (seleccionPendiente === null || guardandoRespuesta) return;
            guardandoRespuesta = true;
            btnContinuar.disabled = true;
            tarjetas.forEach(tarjeta => { tarjeta.disabled = true; });
            mostrarProgreso(desafio.numero);
            // Conserva la selección durante un reintento: el servidor puede haberla guardado.
            const aviso = document.getElementById("avisoIntento");
            aviso.hidden = true;
            try {
                const peticion = await fetch(`/api/intentos/${encodeURIComponent(intentoId)}/respuestas`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json", [cabeceraCsrf]: tokenCsrf },
                    body: JSON.stringify({ ordenDesafio: desafio.orden, opcionSeleccionada: seleccionPendiente })
                });
                if (sesionVencida(peticion)) return;
                if (peticion.status === 409) {
                    guardandoRespuesta = false;
                    window.location.reload();
                    return;
                }
                if (!peticion.ok) throw new Error(`HTTP ${peticion.status}`);
                const confirmacion = await peticion.json();
                respuestas[desafioActual] = confirmacion.respuesta;
                marcador = confirmacion.marcador;
                seleccionPendiente = null;
                actualizarMarcador();
                mostrarRespuesta(confirmacion.respuesta, true);
                registrarActividadSesion();
                mostrarMiniSplash(desafio, confirmacion.respuesta);
            } catch (error) {
                console.error("No se pudo confirmar la respuesta:", error);
                desenlace.hidden = false;
                aviso.hidden = false;
                aviso.textContent = "No se pudo confirmar la respuesta. Pulsa Confirmar de nuevo para recuperar el resultado.";
                btnContinuar.disabled = false;
            } finally {
                guardandoRespuesta = false;
                mostrarProgreso(desafio.numero);
            }
            return;
        }

        if (esUltimo) {
            cerrarMiniSplash();
            abrirPerfil();
        } else {
            desafioActual++;
            misionEnJuego = desafioActual;
            mostrarDesafio(true);
        }
    });

    mostrarProgreso(desafio.numero);
    animarMision();
    if (enfocar) {
        misionCard.querySelector("h2").focus();
    }
}

function abrirPerfil() {
    window.location.assign(`/perfil?diagnostico=${encodeURIComponent(intentoId)}`);
}

function sesionVencida(respuesta) {
    if (respuesta.status === 401 || respuesta.status === 403 || respuesta.redirected) {
        volverAlLogin();
        return true;
    }
    return false;
}

btnEscucharNia.addEventListener("click", () => {
    const feedback = document.getElementById("feedbackDiagnostico");
    const evaluacion = feedback?.querySelector(".mision-resultado strong");
    if (evaluacion) {
        const resultado = evaluacion.innerText.replace(/^[✓⚠]\s*/, "");
        const explicacion = feedback.querySelector("p").innerText.trim();
        hablarNia([resultado, explicacion].filter(Boolean).join(". "));
        return;
    }

    const bloques = misionCard.querySelectorAll(
        ".nia-message p, .diagnostico-consigna > :is(h2, p:not(.mision-etiqueta)), .comparacion-resumen, .estaciones-respuesta"
    );
    const narracion = [...bloques].map((bloque) => bloque.innerText.trim()).filter(Boolean).join("\n");
    if (narracion) {
        hablarNia(narracion);
    }
});

const volverAlCampus = document.getElementById("volverAlCampus");
const avisoVolverAlCampus = document.getElementById("avisoVolverAlCampus");
const salirAlCampus = avisoVolverAlCampus.querySelector('[value="campus"]');
const seguirMision = avisoVolverAlCampus.querySelector('[value="seguir"]');

volverAlCampus.addEventListener("click", (evento) => {
    if (seleccionPendiente === null && !guardandoRespuesta) {
        return;
    }
    evento.preventDefault();
    avisoVolverAlCampus.showModal();
});

avisoVolverAlCampus.addEventListener("cancel", (evento) => {
    evento.preventDefault();
    avisoVolverAlCampus.close("seguir");
});

avisoVolverAlCampus.addEventListener("close", () => {
    if (avisoVolverAlCampus.returnValue === "campus") {
        window.location.assign(volverAlCampus.href);
    } else {
        volverAlCampus.focus();
    }
});

avisoVolverAlCampus.addEventListener("keydown", (evento) => {
    if (evento.key !== "Tab") {
        return;
    }
    const limite = evento.shiftKey ? salirAlCampus : seguirMision;
    if (document.activeElement === limite) {
        evento.preventDefault();
        (evento.shiftKey ? seguirMision : salirAlCampus).focus();
    }
});


function mostrarDiagnosticoNoDisponible(contenido, enlace) {
    misionIntroduccion.innerHTML = `
        <div class="mision-situacion">
            <div class="diagnostico-consigna">
                <h2 id="tituloMision">${contenido}</h2>
            </div>
        </div>
    `;
    misionContenido.innerHTML = `<div class="mision-continuar">${enlace}</div>`;
}

async function iniciarDiagnostico() {
    const parametros = new URLSearchParams(window.location.search);
    const revisar = parametros.get("revisar") === "1";
    const id = parametros.get("intento") ?? (revisar ? leerIntentoActual() : null);
    try {
        if (revisar && !id) {
            mostrarDiagnosticoNoDisponible("El intento no está disponible para revisión.",
                '<a class="btn-primary" href="/perfil">Volver al perfil</a>');
            return;
        }
        const peticion = id
            ? await fetch(`/api/intentos/${encodeURIComponent(id)}`, { cache: "no-store" })
            : await fetch("/api/intentos", { method: "POST", headers: { [cabeceraCsrf]: tokenCsrf } });
        if (sesionVencida(peticion)) return;
        if (!peticion.ok) throw new Error(`HTTP ${peticion.status}`);

        const estado = await peticion.json();
        if ((revisar && !estado.completado) || !estado.desafios.length) {
            mostrarDiagnosticoNoDisponible("No hay preguntas históricas disponibles para revisar.",
                '<a class="btn-primary" href="/perfil">Volver al perfil</a>');
            return;
        }
        intentoId = estado.intentoId;
        marcador = estado.marcador;
        desafios = estado.desafios.map(adaptarDesafio);
        respuestas.splice(0, respuestas.length,
            ...desafios.map(({ orden }) => estado.respuestas.find(r => r.ordenDesafio === orden) ?? null));
        misionEnJuego = Math.min(marcador.respondidas, desafios.length - 1);
        desafioActual = misionEnJuego;
        seleccionPendiente = null;
        if (!revisar) {
            parametros.set("intento", intentoId);
            window.history.replaceState(null, "", `?${parametros}`);
        }
        document.getElementById("maximoDiagnostico").textContent = ` / ${marcador.puntajeMaximo}`;
    } catch (error) {
        console.error("No fue posible cargar el diagnóstico:", error);
        mostrarDiagnosticoNoDisponible("No fue posible cargar la misión en este momento.",
            '<a class="btn-primary" href="/ruta?vista=campus">Volver al campus</a>');
        return;
    }

    actualizarMarcador();
    misionAcompanamiento.hidden = false;
    mostrarDesafio();
}

iniciarDiagnostico();
