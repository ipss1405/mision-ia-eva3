const porId = id => document.getElementById(id);
const vista = porId("fortalecimientoContenido");
const juego = porId("fortalecimientoJuego");
const formulario = porId("fortalecimientoFormulario");
const retro = porId("fortalecimientoRetro");
const estadoPagina = porId("fortalecimientoEstado");
const reintentar = porId("fortalecimientoReintentar");
const responder = porId("fortalecimientoResponder");
const repetir = porId("fortalecimientoRepetir");
const siguiente = porId("fortalecimientoSiguiente");
const splash = porId("fortalecimientoSplash");
const tituloActividad = porId("fortalecimientoTituloActividad");
const tituloResultado = porId("fortalecimientoResultado");
const voz = porId("fortalecimientoEscuchar");
const vozFinal = porId("fortalecimientoEscucharFinal");
const laboratorioNia = porId("laboratorioNia");

const api = "/api/fortalecimiento";
const csrf = document.querySelector('meta[name="csrf-header"]').content;
const token = document.querySelector('meta[name="csrf-token"]').content;
const hayVoz = "speechSynthesis" in window;
let diagnosticoId = new URLSearchParams(window.location.search).get("diagnostico") ?? leerIntentoActual();
let practica;
let enviando = false;
let temporizadorSplash;

async function solicitar(ruta, datos) {
    const opciones = datos === undefined ? { cache: "no-store" } : {
        method: "POST",
        headers: { "Content-Type": "application/json", [csrf]: token },
        body: JSON.stringify(datos)
    };
    const respuesta = await fetch(ruta, opciones);
    if (respuesta.status === 401) {
        window.location.assign("/login");
        throw new Error("Tu sesión terminó. Inicia sesión de nuevo para volver a la práctica.");
    }
    if (!respuesta.ok) {
        const problema = respuesta.status < 500 ? await respuesta.json().catch(() => null) : null;
        throw new Error(problema?.detail || "No pudimos acceder a la práctica. Intenta otra vez.");
    }
    return respuesta.json();
}

function camposDeActividad({ opciones }, respuesta) {
    const campos = porId("fortalecimientoCampos");
    campos.replaceChildren();

    porId("fortalecimientoTipo").textContent = opciones.length ? "Selecciona una alternativa" : "Completa la oración";
    if (opciones.length) {
        opciones.forEach((texto, indice) => {
            const etiqueta = document.createElement("label");
            etiqueta.className = "fortalecimiento-opcion";
            const campo = document.createElement("input");
            campo.type = "radio";
            campo.name = "respuesta";
            campo.value = "ABC"[indice];
            campo.checked = campo.value === respuesta;
            campo.required = indice === 0;
            const letra = document.createElement("span");
            letra.className = "fortalecimiento-opcion-letra";
            letra.textContent = campo.value;
            letra.setAttribute("aria-hidden", "true");
            etiqueta.append(campo, letra, texto);
            campos.append(etiqueta);
        });
        return;
    }

    const etiqueta = document.createElement("label");
    etiqueta.htmlFor = "fortalecimientoPalabra";
    etiqueta.textContent = "Palabra faltante";
    const campo = document.createElement("input");
    campo.id = etiqueta.htmlFor;
    campo.name = "respuesta";
    campo.type = "text";
    campo.maxLength = 120;
    campo.required = true;
    campo.autocomplete = "off";
    campo.placeholder = "Escribe la palabra que falta";
    etiqueta.className = "laboratorio-solo-lector";
    campo.value = respuesta ?? "";
    campos.append(etiqueta, campo);
}

function mostrarEstaciones(actual) {
    const { respondidas, totalActividades } = practica;
    porId("fortalecimientoAvanceLabel").textContent = `${actual ?? respondidas}/${totalActividades}`;
    const estaciones = porId("fortalecimientoEstaciones");
    estaciones.replaceChildren();
    for (let numero = 1; numero <= totalActividades; numero++) {
        const estacion = document.createElement("li");
        const completada = numero <= respondidas;
        const estado = completada ? "completada" : numero === actual ? "en curso" : "pendiente";
        estacion.classList.toggle("estacion-completada", completada);
        if (numero === actual) {
            estacion.setAttribute("aria-current", "step");
        }

        estacion.textContent = completada ? `✓ ${numero}` : numero;
        estacion.setAttribute("aria-label", `Actividad ${numero}, ${estado}`);
        estaciones.append(estacion);
    }
}

function mostrarActividad(actividad, evaluacion = null) {
    const { totalActividades } = practica;
    juego.dataset.tipo = actividad.opciones.length ? "alternativas" : "palabra";
    tituloActividad.textContent = actividad.opciones.length ? `Actividad ${actividad.numero} de ${totalActividades}` : "Completa la palabra que falta";
    porId("fortalecimientoConsigna").textContent = actividad.consigna;
    porId("fortalecimientoOrientacion").textContent = actividad.orientacion || "Lee la situación y decide qué respuesta darías.";
    const evaluada = evaluacion !== null;
    camposDeActividad(actividad, evaluacion?.respuesta);
    porId("fortalecimientoRespuesta").disabled = evaluada;
    responder.hidden = evaluada;
    responder.disabled = true;
    retro.hidden = !evaluada;
    mostrarEstaciones(actividad.numero);
}

function mostrarRetroalimentacion(evaluacion, enfocar) {
    retro.dataset.acierto = evaluacion.correcta;
    porId("fortalecimientoRetroTitulo").textContent =
        `${evaluacion.correcta ? "Respuesta correcta" : "Respuesta incorrecta"} · +${evaluacion.puntos} puntos`;
    porId("fortalecimientoRetroTexto").textContent = evaluacion.explicacion;
    siguiente.textContent = practica.completada ? "Ver resultados" : "Continuar";
    mostrarActividad(evaluacion.pregunta, evaluacion);
    if (enfocar) {
        siguiente.focus();
    }
}

function recompensa(resultado) {
    switch (resultado.puntaje) {
        case 100:
            return { clase: "oro", icono: "♛", titulo: "Dominio excelente",
                mensaje: "Completaste las cuatro actividades correctamente. Aplica lo aprendido en una situación nueva." };
        case 75:
            return { clase: "medalla", icono: "🏅", titulo: "Habilidad fortalecida",
                mensaje: "Alcanzaste la meta de fortalecimiento. Identifica qué criterios te ayudaron a decidir y aplícalos en otra actividad." };
        default:
            return { clase: "animo", icono: "✦", titulo: "¡Cada intento cuenta!",
                mensaje: "Revisa la retroalimentación y los consejos de tu ruta. Puedes volver a practicar cuando quieras." };
    }
}

function mostrarResultado(celebrar, enfocar) {
    const premio = recompensa(practica);
    const final = porId("fortalecimientoFinal");
    final.dataset.premio = premio.clase;
    tituloResultado.textContent = practica.puntaje >= 75 ? "¡Habilidad fortalecida!" : premio.titulo;
    porId("fortalecimientoPuntosFinal").textContent = `${practica.puntaje} / ${practica.puntajeMaximo}`;
    porId("fortalecimientoIndicadorFinal").textContent = `${practica.porcentajeInicial} %`;
    porId("fortalecimientoActividadesFinal").textContent = `${practica.respondidas} / ${practica.totalActividades}`;
    porId("fortalecimientoHabilidadFinal").textContent = practica.habilidad;
    porId("fortalecimientoMensajeFinal").textContent = premio.mensaje;
    porId("fortalecimientoInsignia").hidden = !practica.insignia;
    retro.hidden = true;
    mostrarEstaciones();
    if (celebrar) {
        splash.dataset.premio = premio.clase;
        porId("fortalecimientoSplashIcono").textContent = premio.icono;
        porId("fortalecimientoSplashTitulo").textContent = premio.titulo;
        porId("fortalecimientoSplashPuntos").textContent = `${practica.puntaje} de ${practica.puntajeMaximo} puntos`;
        splash.showModal();
        temporizadorSplash = window.setTimeout(() => splash.close(), 5000);
    } else if (enfocar) {
        tituloResultado.focus();
    }
}

function mostrarMarcador(resultado) {
    porId("fortalecimientoHabilidad").textContent = resultado.habilidad;
    porId("fortalecimientoPorcentaje").textContent = `${resultado.porcentajeInicial} %`;
    porId("fortalecimientoNivel").textContent = resultado.nivel;
    porId("fortalecimientoPuntos").textContent = `${resultado.puntaje} / ${resultado.puntajeMaximo}`;
    porId("laboratorioMarcador").hidden = false;
    porId("laboratorioAvance").hidden = false;
    vista.hidden = false;
    estadoPagina.textContent = "";
    reintentar.hidden = true;
}

function prepararConsejos(diagnostico) {
    const { indicadores, prioridad, respuestasCorrectas, respuestas } = diagnostico;
    porId("laboratorioDiagnostico").textContent =
        `${formatearPorcentajeGeneral(respuestasCorrectas, respuestas.length)} %`;
    const { id } = prioridad ?? indicadores.find(indicador => indicador.porcentaje !== null);
    porId("laboratorioImportancia").textContent = ORIENTACION_POR_HABILIDAD[id];
    porId("laboratorioConsejos").replaceChildren(...RECOMENDACIONES_POR_HABILIDAD[id].map(([titulo, consejo]) => {
        const item = document.createElement("li");
        const nombre = document.createElement("strong");
        nombre.textContent = titulo + ". ";
        item.append(nombre, consejo);
        return item;
    }));
}

function mostrar(resultado, { celebrar = false, enfocar = false } = {}) {
    practica = resultado;
    mostrarMarcador(resultado);

    const evaluacion = resultado.retroalimentacion;
    const revisando = evaluacion != null && evaluacion.actividad === window.history.state?.actividadEvaluada;
    juego.hidden = resultado.completada && !revisando;
    porId("fortalecimientoFinal").hidden = !juego.hidden;
    repetir.hidden = !juego.hidden;
    laboratorioNia.hidden = juego.hidden;
    if (revisando) {
        mostrarRetroalimentacion(evaluacion, enfocar);
        return;
    }
    if (resultado.completada) {
        mostrarResultado(celebrar, enfocar);
        return;
    }
    mostrarActividad(resultado.actividad);
    if (enfocar) {
        tituloActividad.focus();
    }
}

function actualizarUrl(id) {
    const url = new URL(window.location.href);
    if (diagnosticoId) {
        url.searchParams.set("diagnostico", diagnosticoId);
    }
    const navegacion = url.searchParams.get("practica") === id ? window.history.state : null;
    url.searchParams.set("practica", id);
    window.history.replaceState(navegacion, "", url);
}

async function cargar() {
    try {
        const parametros = new URLSearchParams(window.location.search);
        const id = parametros.get("practica");
        if (!id && !diagnosticoId) {
            estadoPagina.textContent = "Completa el diagnóstico y abre tu ruta para iniciar una práctica.";
            return;
        }
        const resultado = id
            ? await solicitar(`${api}/${encodeURIComponent(id)}`)
            : await solicitar(api, { diagnosticoId });
        diagnosticoId = resultado.diagnosticoId;
        actualizarUrl(resultado.id);
        const diagnostico = await consultarResultadoIntento(diagnosticoId);
        if (!diagnostico) {
            throw new Error("No pudimos consultar el resultado del diagnóstico. Vuelve a cargar la práctica.");
        }
        prepararConsejos(diagnostico);
        mostrar(resultado);
    } catch (error) {
        estadoPagina.textContent = error.message;
        reintentar.hidden = false;
    }
}

async function enviar(boton, ruta, datos) {
    if (enviando) {
        return;
    }
    enviando = true;
    boton.disabled = true;
    estadoPagina.textContent = "Guardando…";
    try {
        const resultado = await solicitar(ruta, datos);
        actualizarUrl(resultado.id);
        if (hayVoz) {
            window.speechSynthesis.cancel();
        }
        mostrar(resultado, { enfocar: true });
    } catch (error) {
        estadoPagina.textContent = error.message;
    } finally {
        if (boton !== responder || retro.hidden) boton.disabled = false;
        enviando = false;
    }
}

formulario.addEventListener("input", () => {
    responder.disabled = enviando || !new FormData(formulario).get("respuesta")?.trim();
});

formulario.addEventListener("submit", evento => {
    evento.preventDefault();
    if (responder.disabled || enviando || !retro.hidden || !practica?.actividad) {
        return;
    }
    const actividad = practica.actividad.numero;
    const respuesta = new FormData(formulario).get("respuesta");
    window.history.replaceState({ ...window.history.state, actividadEvaluada: actividad }, "");
    enviar(responder, `${api}/${practica.id}/respuestas`, { actividad, respuesta });
});

siguiente.addEventListener("click", () => {
    if (hayVoz) {
        window.speechSynthesis.cancel();
    }
    window.history.replaceState({ ...window.history.state, actividadEvaluada: null }, "");
    mostrar(practica, { celebrar: practica.completada, enfocar: true });
});
if (hayVoz) {
    voz.hidden = false;
    vozFinal.hidden = false;
    voz.addEventListener("click", () => hablarNia(retro.hidden
        ? `${porId("fortalecimientoConsigna").textContent} ${porId("fortalecimientoOrientacion").textContent}`
        : `${porId("fortalecimientoRetroTitulo").textContent}. ${porId("fortalecimientoRetroTexto").textContent}`));
    vozFinal.addEventListener("click", () => hablarNia(porId("fortalecimientoMensajeFinal").textContent));
}
splash.addEventListener("close", () => {
    window.clearTimeout(temporizadorSplash);
    tituloResultado.focus();
});
repetir.addEventListener("click", () => enviar(repetir, `${api}/${practica.id}/repetir`, {}));
reintentar.addEventListener("click", cargar);
window.addEventListener("pageshow", evento => {
    if (evento.persisted) {
        if (splash.open) {
            splash.close();
        }
        cargar();
    }
});

const volver = porId("laboratorioVolver");
const salida = porId("laboratorioSalida");
volver.addEventListener("click", evento => {
    const borrador = !juego.hidden && retro.hidden && new FormData(formulario).get("respuesta")?.trim();
    if (borrador || enviando && !juego.hidden) {
        evento.preventDefault();
        salida.showModal();
    }
});
salida.addEventListener("cancel", evento => {
    evento.preventDefault();
    salida.close("seguir");
});
salida.addEventListener("close", () => {
    if (salida.returnValue === "campus") {
        window.location.assign(volver.href);
    } else {
        volver.focus();
    }
});
salida.addEventListener("keydown", evento => {
    if (evento.key !== "Tab") return;
    const [salir, seguir] = salida.querySelectorAll("button");
    if (document.activeElement === (evento.shiftKey ? salir : seguir)) {
        evento.preventDefault();
        (evento.shiftKey ? seguir : salir).focus();
    }
});

cargar();
