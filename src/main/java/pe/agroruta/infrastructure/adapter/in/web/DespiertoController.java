package pe.agroruta.infrastructure.adapter.in.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// Render (plan gratis) duerme el servidor tras 15 minutos sin uso y tarda en despertar más de lo que Vercel espera.
// La pantalla de entrada llama aquí hasta que responde, y recién entonces manda el usuario y la clave: así el
// inicio de sesión no se pierde por el camino ni se mandan dos códigos al correo. No toca la base ni datos.
@RestController
public class DespiertoController {

    @GetMapping("/api/publico/despierto")
    public ResponseEntity<Void> despierto() {
        return ResponseEntity.noContent().build();
    }
}
