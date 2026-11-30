package ui;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import mx.desarrollo.entity.Notificacion;
import mx.desarrollo.integration.ServiceFacadeLocator;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Named("notificacionesBean")
@RequestScoped
public class NotificacionesBean implements Serializable {
    private static final ZoneId zona = ZoneId.of("America/Tijuana");
    private static final Locale esp = new Locale("es", "MX");

    @Inject
    private LoginBeanUI loginUI;

    private List<Notificacion> lista;
    private Long noLeidas;

    private boolean esCliente() {
        return "CLIENTE".equals(loginUI.getRol());
    }

    private String tipo() {
        return esCliente() ? "CLIENTE" : "ADMIN";
    }

    private Integer idUsuario() {
        if (esCliente()) {
            return loginUI.getCliente() == null ? null : loginUI.getCliente().getId();
        }
        return loginUI.getUsuario() == null ? null : loginUI.getUsuario().getId();
    }

    public boolean isDisponible() {
        String rol = loginUI.getRol();
        return ("CLIENTE".equals(rol) || "ADMINISTRADOR".equals(rol)) && idUsuario() != null;
    }

    public List<Notificacion> getLista() {
        if (lista == null) {
            lista = isDisponible() ? ServiceFacadeLocator.getInstanceFacadeNotificacion().listar(tipo(), idUsuario(), 50) : new ArrayList<>();
        }
        return lista;
    }

    public long getNoLeidas() {
        if (noLeidas == null) {
            noLeidas = isDisponible() ? ServiceFacadeLocator.getInstanceFacadeNotificacion().contarNoLeidas(tipo(), idUsuario()) : 0L;
        }
        return noLeidas;
    }

    public String getContador() {
        return getNoLeidas() > 99 ? "99+" : String.valueOf(getNoLeidas());
    }

    public void marcarLeida(Integer idNotificacion) {
        if (isDisponible() && idNotificacion != null) {
            ServiceFacadeLocator.getInstanceFacadeNotificacion().marcarLeida(idNotificacion, tipo(), idUsuario());
        }
    }

    public void marcarTodas() {
        if (isDisponible()) {
            ServiceFacadeLocator.getInstanceFacadeNotificacion().marcarTodasLeidas(tipo(), idUsuario());
        }
    }

    public String tiempo(Notificacion n) {
        if (n == null || n.getFechaCreacion() == null) {
            return "";
        }
        long min = ChronoUnit.MINUTES.between(n.getFechaCreacion(), LocalDateTime.now(zona));
        if (min < 1) return "Ahora";
        if (min < 60) return "Hace " + min + " min";
        if (min < 1440) return "Hace " + (min / 60) + " h";
        return n.getFechaCreacion().format(DateTimeFormatter.ofPattern("d MMM, HH:mm", esp));
    }
}