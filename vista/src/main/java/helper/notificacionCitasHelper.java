package helper;

import java.util.ArrayList;
import java.util.List;

public class notificacionCitasHelper {

    public static class AvisoCancelacion {
        private Integer idEstilista;
        private String detalle;

        public AvisoCancelacion(Integer idEstilista, String detalle) {
            this.idEstilista = idEstilista;
            this.detalle = detalle;
        }

        public Integer getIdEstilista() {
            return idEstilista;
        }

        public String getDetalle() {
            return detalle;
        }
    }

    private static final List<AvisoCancelacion> pendientes = new ArrayList<>();

    public static synchronized void registrarCancelacion(Integer idEstilista, String detalle) {
        pendientes.add(new AvisoCancelacion(idEstilista, detalle));
    }


    public static synchronized List<String> extraerPendientes(boolean verTodos, Integer miEstilista) {
        List<String> resultado = new ArrayList<>();
        List<AvisoCancelacion> restantes = new ArrayList<>();

        for (AvisoCancelacion aviso : pendientes) {
            boolean esParaMi = verTodos || (miEstilista != null && miEstilista.equals(aviso.getIdEstilista()));
            if (esParaMi) {
                resultado.add(aviso.getDetalle());
            } else {
                restantes.add(aviso);
            }
        }

        pendientes.clear();
        pendientes.addAll(restantes);
        return resultado;
    }
}