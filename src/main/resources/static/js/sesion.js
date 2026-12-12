const formularioCierre = document.querySelector(".sesion-cierre form");
let ultimaActividadSesion = Date.now();

function limpiarIntentoSesion() {
    sessionStorage.removeItem("misionIaIntentoActual");
    sessionStorage.removeItem("mision-ia:resultado-diagnostico:v1");
}

function volverAlLogin() {
    limpiarIntentoSesion();
    window.location.replace("/login?sesion");
}

async function comprobarSesion() {
    const respuesta = await fetch("/sesion/vigente", {
        method: "POST",
        cache: "no-store",
        redirect: "manual",
        body: new URLSearchParams(new FormData(formularioCierre))
    });
    if (respuesta.status === 401 || respuesta.status === 403 || respuesta.type === "opaqueredirect") {
        return false;
    }
    if (respuesta.status !== 204) {
        throw new Error(`No se pudo validar la sesión (HTTP ${respuesta.status}).`);
    }
    return true;
}

async function registrarActividadSesion() {
    const ahora = Date.now();
    if (ahora - ultimaActividadSesion < 30_000) {
        return;
    }

    ultimaActividadSesion = ahora;
    try {
        if (!await comprobarSesion()) {
            volverAlLogin();
        }
    } catch {
        // Un fallo de red no implica que el servidor haya cerrado la sesión.
    }
}

formularioCierre.addEventListener("submit", limpiarIntentoSesion);

if (formularioCierre.dataset.protegida === "true") {
    let intentoAlSalir;

    window.addEventListener("pagehide", evento => {
        if (evento.persisted) {
            intentoAlSalir = sessionStorage.getItem("misionIaIntentoActual");
            document.documentElement.style.visibility = "hidden";
        }
    });

    window.addEventListener("pageshow", async evento => {
        if (!evento.persisted) {
            return;
        }
        try {
            if (!await comprobarSesion()) {
                volverAlLogin();
                return;
            }
            if (intentoAlSalir !== sessionStorage.getItem("misionIaIntentoActual")) {
                window.location.reload();
                return;
            }
            document.documentElement.style.visibility = "";
        } catch {
            window.location.reload();
        }
    });
}
