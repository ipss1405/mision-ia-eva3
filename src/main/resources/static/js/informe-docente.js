const imprimirInforme = () => window.print();
document.getElementById("imprimirInforme").addEventListener("click", imprimirInforme);
if (new URLSearchParams(window.location.search).get("imprimir") === "true") {
    window.addEventListener("load", imprimirInforme, { once: true });
}