// Mapas de Envíos y Seguimiento: no salen del Perú. Sin copias repetidas del mundo y sin poder alejarse tanto
// que se pierda la ruta (mismo criterio que el mapa de Destinos y el de clima de integraciones).
'use strict';

window.MapaPeru = (function () {
    const PERU = L.latLngBounds([-18.6, -81.6], [0.2, -68.4]).pad(0.15);

    /** Teselas de OpenStreetMap sin repetir el mundo a los lados. */
    function capaBase(mapa, opciones) {
        return L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',
            Object.assign({noWrap: true, bounds: PERU.pad(1)}, opciones)).addTo(mapa);
    }

    /** Lo más lejos que se ve es el Perú entero; se recalcula cuando el mapa cambia de tamaño. */
    function limitar(mapa) {
        mapa.options.maxBoundsViscosity = 1;
        mapa.setMaxBounds(PERU);
        const ajustar = () => {
            if (mapa.getSize().x > 0) {
                mapa.setMinZoom(mapa.getBoundsZoom(PERU));
            }
        };
        ajustar();
        mapa.on('resize', ajustar);
        return mapa;
    }

    return {capaBase, limitar};
})();
