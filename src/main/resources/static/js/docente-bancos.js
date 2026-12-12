document.querySelectorAll("[data-filtros-servidor]").forEach(formulario => {
    let espera;
    const buscar = formulario.elements.buscar;
    const enviar = () => formulario.requestSubmit();

    formulario.addEventListener("submit", () => clearTimeout(espera));
    formulario.querySelectorAll("select").forEach(campo => campo.addEventListener("change", enviar));
    buscar.addEventListener("input", () => {
        clearTimeout(espera);
        espera = setTimeout(() => {
            sessionStorage.setItem("buscarDocente", location.pathname);
            enviar();
        }, 500);
    });

    if (sessionStorage.getItem("buscarDocente") === location.pathname) {
        sessionStorage.removeItem("buscarDocente");
        buscar.focus();
        buscar.setSelectionRange(buscar.value.length, buscar.value.length);
    }
});
