package pe.agroruta.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.HuellaNoValidaException;
import pe.agroruta.domain.port.out.CredencialHuellaRepositoryPort;
import pe.agroruta.domain.port.out.VerificadorHuellaPort;

/** Dobles para probar la huella sin navegador: el «equipo» firma escribiendo «firma:» + el desafío. */
final class HuellasFalsas {

    private HuellasFalsas() {
    }

    static class CredencialesEnMemoria implements CredencialHuellaRepositoryPort {
        final List<CredencialHuella> credenciales = new ArrayList<>();

        @Override
        public CredencialHuella guardar(CredencialHuella credencial) {
            CredencialHuella guardada = credencial.conId((long) credenciales.size() + 1);
            credenciales.add(guardada);
            return guardada;
        }

        @Override
        public List<CredencialHuella> listar() {
            return List.copyOf(credenciales);
        }

        @Override
        public List<CredencialHuella> deUsuario(Long idUsuario) {
            return credenciales.stream().filter(c -> c.idUsuario().equals(idUsuario)).toList();
        }

        @Override
        public Optional<CredencialHuella> buscarPorIdCredencial(String idCredencial) {
            return credenciales.stream().filter(c -> c.idCredencial().equals(idCredencial)).findFirst();
        }

        @Override
        public void registrarUso(Long idHuella, long contadorFirmas, Instant ahora) {
            credenciales.replaceAll(c -> c.idHuella().equals(idHuella) ? c.conUso(contadorFirmas, ahora) : c);
        }

        @Override
        public boolean quitar(Long idHuella) {
            return credenciales.removeIf(c -> c.idHuella().equals(idHuella));
        }
    }

    static class VerificadorFalso implements VerificadorHuellaPort {
        private int desafios = 0;

        @Override
        public String dominio() {
            return "localhost";
        }

        @Override
        public String nuevoDesafio() {
            desafios++;
            return "desafio-" + desafios;
        }

        @Override
        public LlaveRegistrada verificarRegistro(String desafio, RespuestaRegistro respuesta) {
            if (!respuesta.datosCliente().equals(firma(desafio))) {
                throw new HuellaNoValidaException();
            }
            return new LlaveRegistrada("cred-" + respuesta.objetoAtestacion(), "llave-" + respuesta.objetoAtestacion(),
                    0);
        }

        @Override
        public long verificarEntrada(String desafio, CredencialHuella credencial, RespuestaEntrada respuesta) {
            if (!respuesta.firma().equals(firma(desafio))) {
                throw new HuellaNoValidaException();
            }
            return credencial.contadorFirmas() + 1;
        }

        static String firma(String desafio) {
            return "firma:" + desafio;
        }
    }
}
