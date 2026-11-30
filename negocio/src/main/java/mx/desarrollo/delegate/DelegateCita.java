package mx.desarrollo.delegate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import mx.desarrollo.entity.Cita;
import mx.desarrollo.entity.Estilista;
import mx.desarrollo.persistence.dao.CitaDAO;
import mx.desarrollo.persistence.integration.ServiceLocator;
import mx.desarrollo.persistence.persistence.HibernateUtil;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

public class DelegateCita {
    private CitaDAO citaDAO;

    public DelegateCita() {
        this.citaDAO = ServiceLocator.getInstanceCitaDAO();
    }

    public void saveCita(Cita cita) {
        ServiceLocator.getInstanceCitaDAO().save(cita);
    }

    public void updateCita(Cita cita){
        ServiceLocator.getInstanceCitaDAO().update(cita);
    }

    public void deleteCita(Cita cita){
        ServiceLocator.getInstanceCitaDAO().delete(cita);
    }

    public void darDeBajaCita(Integer idCita) {
        citaDAO.eliminarCita(idCita);
    }

    public List<Cita> findAll(){
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            return new CitaDAO(em).findAll();
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }
    }

    public List<Cita> ObtenerCitasIndividuales(Integer idEstilista){
        return ServiceLocator.getInstanceCitaDAO().findFromWhere("idEstilista","id",String.valueOf(idEstilista));
    }

    public void guardarCitaConServicios(Cita cita, List<Integer> idsServicios) {
        EntityManager em = HibernateUtil.getEntityManager();

        try {
            CitaDAO citaDAO = new CitaDAO(em);
            citaDAO.guardarCitaConServicios(cita, idsServicios);
        } finally {

            if (em != null && em.isOpen()) {
                em.close();
            }
        }
    }

    public List<Cita> obtenerPendientes() {
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            return new CitaDAO(em).obtenerPendientes();
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }
    }

    public Set<Integer> obtenerIdsPendientes() {
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            return new CitaDAO(em).obtenerIdsPendientes();
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }
    }

    public boolean aceptarSolicitud(Integer idCita, Integer idAdministrador) {
        return citaDAO.aceptarSolicitud(idCita, idAdministrador);
    }

    public boolean rechazarSolicitud(Integer idCita) {
        return citaDAO.rechazarSolicitud(idCita);
    }

    public boolean traslapeEstilista(Integer idEstilista, LocalDate fecha, LocalTime nuevaHoraInicio, LocalTime nuevaHoraFin, Integer idCitaIgnorar) {
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            return new CitaDAO(em).traslapeEstilista(idEstilista, fecha, nuevaHoraInicio, nuevaHoraFin, idCitaIgnorar);
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }
    }

    public boolean traslapeCliente(Integer idCliente, LocalDate fecha, LocalTime nuevaHoraInicio, LocalTime nuevaHoraFin, Integer idCitaIgnorar) {
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            return new CitaDAO(em).traslapeCliente(idCliente, fecha, nuevaHoraInicio, nuevaHoraFin, idCitaIgnorar);
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }
    }

    public void actualizarCitaConServicios(Integer idCita, Integer idCliente, String nombreCliente, String telefonoCliente, String correoCliente, Integer idEstilista, LocalDate fecha, LocalTime hora, List<Integer> idsServicios) {
        citaDAO.actualizarCitaConServicios(idCita, idCliente, nombreCliente, telefonoCliente, correoCliente, idEstilista, fecha, hora, idsServicios);
    }

    public boolean actualizarCitaCliente(Integer idCita, Integer idCliente, Integer idEstilista,
                                         LocalDate fecha, LocalTime horaInicio, List<Integer> idsServicios) {
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            return new CitaDAO(em).actualizarCitaCliente(
                    idCita, idCliente, idEstilista, fecha, horaInicio, idsServicios
            );
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }
    }

}
