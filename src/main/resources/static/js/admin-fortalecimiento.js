const tipoActividad = document.getElementById("tipo");

function mostrarCamposDeActividad() {
    document.querySelectorAll("[data-tipo-actividad]").forEach(grupo => {
        const aplica = grupo.dataset.tipoActividad === tipoActividad.value;
        grupo.hidden = !aplica;
        grupo.querySelectorAll("textarea").forEach(campo => {
            campo.disabled = !aplica;
        });
    });
}

tipoActividad.addEventListener("change", mostrarCamposDeActividad);
mostrarCamposDeActividad();
