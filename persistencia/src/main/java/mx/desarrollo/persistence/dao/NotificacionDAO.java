package mx.desarrollo.persistence.dao;

import jakarta.persistence.EntityManager;
import mx.desarrollo.entity.Notificacion;
import mx.desarrollo.persistence.persistence.AbstractDAO;

import java.util.List;

public class NotificacionDAO extends AbstractDAO<Notificacion> {
    private final EntityManager entityManager;

    public NotificacionDAO(EntityManager em) {
        super(Notificacion.class);
        this.entityManager = em;
    }

    @Override
    public EntityManager getEntityManager() {
        return entityManager;
    }

    public List<Notificacion> listar(String tipo, Integer id, int limite) {
        return entityManager.createQuery("SELECT n FROM Notificacion n WHERE n.tipoDestinatario = :t AND n.idDestinatario = :i " + "ORDER BY n.fechaCreacion DESC, n.id DESC", Notificacion.class).setParameter("t", tipo).setParameter("i", id).setMaxResults(limite).getResultList();
    }

    public long contarNoLeidas(String tipo, Integer id) {
        return entityManager.createQuery("SELECT COUNT(n) FROM Notificacion n WHERE n.tipoDestinatario = :t " + "AND n.idDestinatario = :i AND n.leida = false", Long.class).setParameter("t", tipo).setParameter("i", id).getSingleResult();
    }

    public void marcarLeida(Integer idNotificacion, String tipo, Integer id) {
        execute(em -> em.createQuery("UPDATE Notificacion n SET n.leida = true WHERE n.id = :n " + "AND n.tipoDestinatario = :t AND n.idDestinatario = :i").setParameter("n", idNotificacion).setParameter("t", tipo).setParameter("i", id).executeUpdate());
    }

    public void marcarTodasLeidas(String tipo, Integer id) {
        execute(em -> em.createQuery("UPDATE Notificacion n SET n.leida = true WHERE n.tipoDestinatario = :t " + "AND n.idDestinatario = :i AND n.leida = false").setParameter("t", tipo).setParameter("i", id).executeUpdate());
    }

    public void borrarStockSinLeer(Integer idAdmin) {
        execute(em -> em.createQuery("DELETE FROM Notificacion n WHERE n.tipoDestinatario = 'ADMIN' " + "AND n.idDestinatario = :i AND n.categoria = 'STOCK' AND n.leida = false").setParameter("i", idAdmin).executeUpdate());
    }

    public List<Integer> idsAdminsDeEstilista(Integer idEstilista) {
        return entityManager.createQuery("SELECT a.id FROM Administrador a WHERE a.idEstilista = :e " + "OR a.id = (SELECT MIN(b.id) FROM Administrador b)", Integer.class).setParameter("e", idEstilista).getResultList();
    }
}