package helper;

import java.util.ArrayList;
import java.util.List;
import mx.desarrollo.integration.ServiceFacadeLocator;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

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

    public static void registrarCancelacion(Integer idEstilista, String detalle) {
        notificarEstilista(idEstilista, "CITA", "Cita cancelada", detalle);
    }

    public static void notificarEstilista(Integer idEstilista, String categoria, String titulo, String mensaje) {
        try {
            ServiceFacadeLocator.getInstanceFacadeNotificacion().notificarAdminsDeEstilista(idEstilista, categoria, titulo, mensaje);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void notificarCliente(Integer idCliente, String titulo, String mensaje) {
        if (idCliente == null) return;
        try {
            ServiceFacadeLocator.getInstanceFacadeNotificacion().notificarCliente(idCliente, "CITA", titulo, mensaje);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static String describir(LocalDate fecha, LocalTime hora) {
        return fecha.format(DateTimeFormatter.ofPattern("d 'de' MMMM", new Locale("es", "MX"))) + " a las " + hora.format(DateTimeFormatter.ofPattern("HH:mm"));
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