package mx.desarrollo.facade;

import mx.desarrollo.delegate.DelegateCita;
import mx.desarrollo.entity.Cita;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

public class FacadeCita {

    private final DelegateCita delegateCita;

    public FacadeCita() {
        this.delegateCita = new DelegateCita();
    }

    public void guardarCita(Cita cita) {
        delegateCita.saveCita(cita);
    }

    public void actualizarCita(Cita cita) {
        delegateCita.updateCita(cita);
    }

    public void eliminarCita(Cita cita) {
        delegateCita.deleteCita(cita);
    }

    public List<Cita> findAll() {
        return delegateCita.findAll();
    }

    public List<Cita> ObtenerPorEstilista (Integer idEstilista){
return delegateCita.ObtenerCitasIndividuales(idEstilista);
    }

    public void guardarCitaConServicios(Cita cita, List<Integer> idsServicios) {
        delegateCita.guardarCitaConServicios(cita, idsServicios);
    }

    public void darDeBajaCita(Integer idCita) {
        delegateCita.darDeBajaCita(idCita);
    }

    public boolean traslapeEstilista(Integer idEstilista, LocalDate fecha, LocalTime nuevaHoraInicio, LocalTime nuevaHoraFin, Integer idCitaIgnorar) {
        return delegateCita.traslapeEstilista(idEstilista, fecha, nuevaHoraInicio, nuevaHoraFin, idCitaIgnorar);
    }

    public boolean traslapeCliente(Integer idCliente, LocalDate fecha, LocalTime nuevaHoraInicio, LocalTime nuevaHoraFin, Integer idCitaIgnorar) {
        return delegateCita.traslapeCliente(idCliente, fecha, nuevaHoraInicio, nuevaHoraFin, idCitaIgnorar);
    }

    public List<Cita> obtenerPendientes() {
        return delegateCita.obtenerPendientes();
    }

    public Set<Integer> obtenerIdsPendientes() {
        return delegateCita.obtenerIdsPendientes();
    }

    public boolean aceptarSolicitud(Integer idCita, Integer idAdministrador) {
        return delegateCita.aceptarSolicitud(idCita, idAdministrador);
    }

    public boolean rechazarSolicitud(Integer idCita) {
        return delegateCita.rechazarSolicitud(idCita);
    }

    public void actualizarCitaConServicios(Integer idCita, Integer idCliente, String nombreCliente, String telefonoCliente, String correoCliente, Integer idEstilista, LocalDate fecha, LocalTime hora, List<Integer> idsServicios) {
        delegateCita.actualizarCitaConServicios(idCita, idCliente, nombreCliente, telefonoCliente, correoCliente, idEstilista, fecha, hora, idsServicios);
    }

    public boolean actualizarCitaCliente(Integer idCita, Integer idCliente, Integer idEstilista,
                                         LocalDate fecha, LocalTime horaInicio, List<Integer> idsServicios) {
        return delegateCita.actualizarCitaCliente(
                idCita, idCliente, idEstilista, fecha, horaInicio, idsServicios
        );
    }

}
