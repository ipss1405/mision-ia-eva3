document.querySelectorAll("[data-mostrar-clave]").forEach(boton => {
    const campo = document.getElementById(boton.dataset.mostrarClave);
    boton.hidden = false;
    boton.addEventListener("click", () => {
        const visible = campo.type === "password";
        campo.type = visible ? "text" : "password";
        boton.textContent = visible ? "Ocultar" : "Mostrar";
        boton.setAttribute("aria-pressed", String(visible));
    });
});

const guardianes = document.querySelectorAll(".acceso-personaje");
guardianes.forEach(boton => {
    const guardian = boton.parentElement;
    boton.addEventListener("click", () => {
        const abrir = boton.getAttribute("aria-expanded") === "false";
        guardianes.forEach(otro => otro.setAttribute("aria-expanded", "false"));
        guardian.toggleAttribute("data-silenciado", !abrir);
        boton.setAttribute("aria-expanded", String(abrir));
    });

    boton.addEventListener("keydown", evento => {
        if (evento.key === "Escape") {
            boton.setAttribute("aria-expanded", "false");
            guardian.setAttribute("data-silenciado", "");
        }
    });
    boton.addEventListener("blur", () => guardian.removeAttribute("data-silenciado"));
    guardian.addEventListener("pointerleave", () => guardian.removeAttribute("data-silenciado"));
});
