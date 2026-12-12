const campusEscuchar = document.getElementById("campusEscuchar");
if ("speechSynthesis" in window) {
    campusEscuchar.hidden = false;
    campusEscuchar.addEventListener("click", () => {
        hablarNia(document.getElementById("campusMensaje").textContent.trim());
    });
}