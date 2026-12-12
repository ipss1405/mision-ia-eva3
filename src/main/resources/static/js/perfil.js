function mostrarLecturaNia({ fortaleza, prioridad, equilibrado, indicadores }) {
    const mensajeFortaleza = document.getElementById("perfilFortaleza");
    const mensajePrioridad = document.getElementById("perfilPrioridad");
    const medidos = indicadores.filter(i => i.porcentaje !== null).length;

    if (equilibrado) {
        mensajeFortaleza.textContent = medidos === indicadores.length
            ? "Perfil equilibrado. Alcanzaste el nivel máximo en los cinco indicadores de este diagnóstico."
            : "Alcanzaste el nivel máximo en las habilidades con evidencia.";
        mensajePrioridad.textContent = "No se detectó una prioridad de fortalecimiento en este diagnóstico.";
        return;
    }

    if (medidos > 1 && fortaleza.porcentaje === prioridad.porcentaje) {
        mensajeFortaleza.textContent = "Los indicadores con evidencia tienen el mismo resultado.";
        mensajePrioridad.textContent = `Puedes empezar por fortalecer ${prioridad.nombre} (${prioridad.porcentaje} %).`;
        return;
    }

    mensajeFortaleza.textContent = `Tu indicador más alto en este diagnóstico es ${fortaleza.nombre} (${fortaleza.porcentaje} %).`;
    mensajePrioridad.textContent = `Te sugiero empezar por fortalecer ${prioridad.nombre} (${prioridad.porcentaje} %).`;
}

function mostrarMarcadorPerfil({ respuestasCorrectas, respuestas, puntajeJuego, puntajeMaximo, mejorRacha }) {
    const formatoPuntos = new Intl.NumberFormat("es-CL", { useGrouping: true });
    document.getElementById("perfilAciertos").textContent = `${respuestasCorrectas} de ${respuestas.length}`;
    document.getElementById("perfilPuntaje").textContent = `${formatoPuntos.format(puntajeJuego)} / ${formatoPuntos.format(puntajeMaximo)}`;
    document.getElementById("perfilRacha").textContent = `x${mejorRacha}`;
}

function mostrarLogrosPerfil({ respuestasCorrectas, respuestas }) {
    const total = respuestas.length;
    if (total === 0 || !Number.isInteger(respuestasCorrectas) ||
        respuestasCorrectas < 0 || respuestasCorrectas > total) {
        return;
    }

    const perfecto = respuestasCorrectas === total;
    const plata = respuestasCorrectas * 10 >= total * 7;
    const trofeo = perfecto ? "Oro" : plata ? "Plata" : "Bronce";
    const porcentaje = formatearPorcentajeGeneral(respuestasCorrectas, total);
    const tarjeta = document.getElementById("perfilTrofeo");
    tarjeta.dataset.trofeo = trofeo.toLowerCase();
    document.getElementById("perfilTrofeoNombre").textContent = `Trofeo de ${trofeo}`;
    document.getElementById("perfilTrofeoPorcentaje").textContent = `${porcentaje} %`;

    tarjeta.hidden = false;
}

function mostrarGuardianesPerfil({ respuestasCorrectas, respuestas, indicadores }) {
    const perfecto = respuestasCorrectas === respuestas.length;
    const verificacion = indicadores.find(indicador => indicador.id === "verificacion")?.porcentaje;
    const guardianes = [
        { nombre: "Pixel", desbloqueado: true, descripcion: "Te anima a explorar.",
            condicion: "Completa el diagnóstico para conseguirlo." },
        { nombre: "Lumi", desbloqueado: typeof verificacion === "number" && verificacion >= 70,
            descripcion: "Te invita a pensar con calma.",
            condicion: "Consíguela con un 70 % o más en Verificación de información." },
        { nombre: "Chispa", desbloqueado: perfecto, descripcion: "Te anima a seguir.",
            condicion: "Acierta en todas las misiones para conseguirla." }
    ];

    const coleccion = document.getElementById("perfilGuardianes");
    const detalle = document.getElementById("perfilGuardianDetalle");
    coleccion.innerHTML = guardianes.map(({ nombre, desbloqueado }) => {
        const id = nombre.toLowerCase();
        return `
            <li class="perfil-guardian ${desbloqueado ? "es-desbloqueado" : ""}" data-guardian="${id}">
                <button type="button" aria-controls="perfilGuardianDetalle" aria-expanded="false">
                    <img src="/img/${id}.webp" alt="" width="74" height="74">
                    <span class="perfil-guardian-sello" aria-hidden="true">${desbloqueado ? "✦" : "🔒"}</span>
                    <strong>${nombre}</strong>
                    <span class="perfil-guardian-estado">${desbloqueado ? "Desbloqueado" : "Por descubrir"}</span>
                </button>
            </li>
        `;
    }).join("");

    coleccion.querySelectorAll("button").forEach((boton, indice) => {
        const { nombre, descripcion, condicion } = guardianes[indice];
        boton.addEventListener("click", () => {
            const abrir = boton.getAttribute("aria-expanded") === "false";
            coleccion.querySelector('[aria-expanded="true"]')?.setAttribute("aria-expanded", "false");
            boton.setAttribute("aria-expanded", String(abrir));
            detalle.textContent = abrir ? `${nombre}. ${descripcion} ${condicion}` : "";
        });
    });


    document.getElementById("perfilColeccion").hidden = false;
}

function prepararInformePerfil() {
    const informe = document.getElementById("perfilInforme");
    document.getElementById("perfilVerInforme").addEventListener("click", () => {
        const resumen = document.getElementById("perfilResumen").cloneNode(true);
        resumen.removeAttribute("id");
        resumen.querySelectorAll("[id], [aria-labelledby]").forEach(elemento => {
            elemento.removeAttribute("id");
            elemento.removeAttribute("aria-labelledby");
        });
        document.getElementById("perfilInformeContenido").replaceChildren(resumen);
        informe.showModal();
    });
    document.getElementById("perfilImprimir").addEventListener("click", () => {
        informe.close();
        window.print();
    });
}

async function iniciarPerfil() {
    const solicitado = new URLSearchParams(window.location.search).get("diagnostico");
    const intentoId = solicitado ?? leerIntentoActual();
    const resultado = await consultarResultadoIntento(intentoId);
    if (!resultado || (!solicitado && intentoId !== leerIntentoActual())) {
        return;
    }

    if (solicitado) {
        try {
            sessionStorage.setItem(CLAVE_INTENTO_ACTUAL, intentoId);
        } catch {
            // El perfil sigue disponible si el navegador restringe el almacenamiento.
        }
    }


    if (document.getElementById("perfilColeccion")) {
        mostrarGuardianesPerfil(resultado);
        document.getElementById("perfilSinResultados").hidden = true;
        return;
    }

    const panelLogros = document.getElementById("perfilLogros");
    if (panelLogros) {
        mostrarLogrosPerfil(resultado);
        document.getElementById("perfilSinResultados").hidden = true;
        panelLogros.hidden = false;
        return;
    }

    const { indicadores } = resultado;
    const tarjetas = indicadores.map(({ id, nombre, porcentaje, nivel }) => `
        <li data-habilidad="${id}">
            <div class="resultado-habilidad-cabecera">
                <h3>${nombre}</h3>
                ${porcentaje === null ? "" : `<strong>${porcentaje} %</strong>`}
            </div>
            <p class="resultado-nivel${porcentaje === null ? "" : " resultado-solo-lector"}">${nivel}</p>
            ${porcentaje === null ? "" : `<progress value="${porcentaje}" max="100" aria-hidden="true"></progress>`}
        </li>
    `).join("");

    document.getElementById("perfilHabilidades").innerHTML = tarjetas;


    mostrarLecturaNia(resultado);
    mostrarMarcadorPerfil(resultado);
    document.getElementById("perfilVerRuta").href = `/ruta?diagnostico=${encodeURIComponent(intentoId)}`;
    document.querySelector('a[href="/diagnostico?revisar=1"]').href =
        `/diagnostico?revisar=1&intento=${encodeURIComponent(intentoId)}`;
    prepararInformePerfil();

    if ("speechSynthesis" in window) {
        const botonVoz = document.getElementById("perfilEscucharNia");
        botonVoz.addEventListener("click", () => {
            const fortaleza = document.getElementById("perfilFortaleza").textContent;
            const prioridad = document.getElementById("perfilPrioridad").textContent;
            hablarNia(`${fortaleza} ${prioridad}`);
        });
        botonVoz.hidden = false;
    }
    document.getElementById("perfilSinResultados").hidden = true;
    document.getElementById("perfilResultados").hidden = false;
    document.getElementById("perfilSubtitulo").hidden = false;
    if (solicitado && window.location.hash) {
        document.getElementById(window.location.hash.slice(1))?.scrollIntoView();
    }
}

iniciarPerfil();
