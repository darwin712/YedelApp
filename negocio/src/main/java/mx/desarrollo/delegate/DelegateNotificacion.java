package mx.desarrollo.delegate;

import jakarta.persistence.EntityManager;
import mx.desarrollo.entity.Notificacion;
import mx.desarrollo.persistence.dao.NotificacionDAO;
import mx.desarrollo.persistence.persistence.HibernateUtil;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Function;

public class DelegateNotificacion {
    private <R> R conDao(Function<NotificacionDAO, R> accion) {
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            return accion.apply(new NotificacionDAO(em));
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }
    }

    private static String recortar(String texto, int max) {
        if (texto == null) return "";
        return texto.length() > max ? texto.substring(0, max) : texto;
    }

    private Notificacion nueva(String tipo, Integer id, String categoria, String titulo, String mensaje) {
        Notificacion n = new Notificacion();
        n.setTipoDestinatario(tipo);
        n.setIdDestinatario(id);
        n.setCategoria(categoria);
        n.setTitulo(recortar(titulo, 120));
        n.setMensaje(recortar(mensaje, 1000));
        n.setFechaCreacion(LocalDateTime.now(ZoneId.of("America/Tijuana")));
        n.setLeida(false);
        return n;
    }

    public void notificarCliente(Integer idCliente, String categoria, String titulo, String mensaje) {
        if (idCliente == null){
            return;
        }
        conDao(dao -> { dao.save(nueva("CLIENTE", idCliente, categoria, titulo, mensaje)); return null; });
    }

    public void notificarAdminsDeEstilista(Integer idEstilista, String categoria, String titulo, String mensaje) {
        conDao(dao -> {
            for (Integer idAdmin : dao.idsAdminsDeEstilista(idEstilista)) {
                dao.save(nueva("ADMIN", idAdmin, categoria, titulo, mensaje));
            }
            return null;
        });
    }

    public void reemplazarStock(Integer idAdmin, String texto) {
        conDao(dao -> {
            dao.borrarStockSinLeer(idAdmin);
            if (texto != null && !texto.isBlank()) {
                dao.save(nueva("ADMIN", idAdmin, "STOCK", "Falta de stock", texto));
            }
            return null;
        });
    }

    public List<Notificacion> listar(String tipo, Integer id, int limite) {
        return conDao(dao -> dao.listar(tipo, id, limite));
    }

    public long contarNoLeidas(String tipo, Integer id) {
        return conDao(dao -> dao.contarNoLeidas(tipo, id));
    }

    public void marcarLeida(Integer idNotificacion, String tipo, Integer id) {
        conDao(dao -> { dao.marcarLeida(idNotificacion, tipo, id); return null; });
    }

    public void marcarTodasLeidas(String tipo, Integer id) {
        conDao(dao -> { dao.marcarTodasLeidas(tipo, id); return null; });
    }
}