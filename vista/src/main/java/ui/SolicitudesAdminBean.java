package ui;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.persistence.EntityManager;
import mx.desarrollo.entity.Cita;
import mx.desarrollo.entity.Cliente;
import mx.desarrollo.entity.Estilista;
import mx.desarrollo.entity.Servicio;
import mx.desarrollo.integration.ServiceFacadeLocator;
import mx.desarrollo.persistence.persistence.HibernateUtil;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import helper.notificacionCitasHelper;

@Named("solicitudesAdminBean")
@ViewScoped
public class SolicitudesAdminBean implements Serializable {

    private static final ZoneId zona = ZoneId.of("America/Tijuana");
    private static final Locale esp = new Locale("es", "MX");
    private static final int duracionDefault = 60;

    @Inject
    private LoginBeanUI loginUI;

    private List<Solicitud> solicitudes = new ArrayList<>();

    @PostConstruct
    public void init() {
        cargarSolicitudes();
    }

    public void cargarSolicitudes() {
        solicitudes = new ArrayList<>();

        boolean principal = loginUI != null && loginUI.isPrincipal();
        Integer miEstilista = loginUI == null ? null : loginUI.getIdEstilista();

        if (!principal && miEstilista == null) {
            return;
        }

        Map<Integer, Cliente> clientes = new HashMap<>();
        for (Cliente cliente : ServiceFacadeLocator.getInstanceFacadeCliente().findAll()) {
            clientes.put(cliente.getId(), cliente);
        }

        Map<Integer, String> estilistas = new HashMap<>();
        for (Estilista estilista : ServiceFacadeLocator.getInstanceFacadeEstilista().findAll()) {
            estilistas.put(estilista.getId(), unirNombre(estilista.getNombre(), estilista.getApellidoP(), estilista.getApellidoM()));
        }

        Map<Integer, Servicio> servicios = new HashMap<>();
        for (Servicio servicio : ServiceFacadeLocator.getInstanceFacadeServicio().findAll()) {
            servicios.put(servicio.getId(), servicio);
        }

        Map<Integer, List<Integer>> serviciosPorCita = obtenerServiciosPorCita();
        LocalDateTime ahora = LocalDateTime.now(zona);

        for (Cita cita : ServiceFacadeLocator.getInstanceFacadeCita().obtenerPendientes()) {
            if (cita.getFecha() == null || cita.getHoraInicio() == null) {
                continue;
            }
            if (!principal && !miEstilista.equals(cita.getIdEstilista())) {
                continue;
            }

            Cliente cliente = clientes.get(cita.getIdCliente());
            String nombreCliente = cliente != null
                    ? unirNombre(cliente.getNombre(), cliente.getApellidoP(), cliente.getApellidoM())
                    : cita.getNombreCliente();
            if (nombreCliente == null || nombreCliente.isBlank()) {
                nombreCliente = "Cliente no registrado";
            }
            String telefono = cliente != null ? cliente.getTelefono() : cita.getTelefonoCliente();
            String correo = cliente != null ? cliente.getCorreo() : cita.getCorreoCliente();

            List<String> nombresServicios = new ArrayList<>();
            int duracion = 0;
            BigDecimal precio = BigDecimal.ZERO;
            for (Integer idServicio : serviciosPorCita.getOrDefault(cita.getId(), new ArrayList<>())) {
                Servicio servicio = servicios.get(idServicio);
                if (servicio != null) {
                    nombresServicios.add(servicio.getNombre());
                    duracion += servicio.getDuracionMin() == null ? 0 : servicio.getDuracionMin();
                    precio = precio.add(servicio.getPrecio() == null ? BigDecimal.ZERO : servicio.getPrecio());
                }
            }
            if (duracion <= 0) {
                duracion = duracionDefault;
            }

            LocalDateTime inicio = cita.getFecha().atTime(cita.getHoraInicio());
            LocalDateTime fin = inicio.plusMinutes(duracion);

            solicitudes.add(new Solicitud(
                    cita.getId(),
                    nombreCliente,
                    telefono == null || telefono.isBlank() ? "—" : telefono,
                    correo == null || correo.isBlank() ? "—" : correo,
                    estilistas.getOrDefault(cita.getIdEstilista(), "Sin empleado"),
                    nombresServicios.isEmpty() ? "Sin servicio" : String.join(", ", nombresServicios),
                    precio,
                    inicio,
                    fin,
                    inicio.isBefore(ahora)));
        }
    }

    private Map<Integer, List<Integer>> obtenerServiciosPorCita() {
        Map<Integer, List<Integer>> mapa = new HashMap<>();
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            @SuppressWarnings("unchecked")
            List<Object[]> filas = em.createNativeQuery("SELECT id_cita, id_servicio FROM cita_servicio").getResultList();
            for (Object[] fila : filas) {
                int idCita = ((Number) fila[0]).intValue();
                int idServicio = ((Number) fila[1]).intValue();
                mapa.computeIfAbsent(idCita, valor -> new ArrayList<>()).add(idServicio);
            }
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }
        return mapa;
    }

    private Cita buscarCita(Integer idCita) {
        for (Cita c : ServiceFacadeLocator.getInstanceFacadeCita().findAll()) {
            if (idCita.equals(c.getId())) {
                return c;
            }
        }
        return null;
    }

    private void notificarSolicitud(Cita cita, boolean aceptada) {
        if (cita == null || cita.getIdCliente() == null || cita.getFecha() == null || cita.getHoraInicio() == null) {
            return;
        }
        String cuando = notificacionCitasHelper.describir(cita.getFecha(), cita.getHoraInicio());
        if (aceptada) {
            notificacionCitasHelper.notificarCliente(cita.getIdCliente(), "Cita aceptada", "Tu cita del " + cuando + " fue aceptada.");
        } else {
            notificacionCitasHelper.notificarCliente(cita.getIdCliente(), "Solicitud rechazada", "Tu solicitud de cita del " + cuando + " no pudo ser aceptada.");
        }
    }

    public void aceptar(Integer idCita) {
        try {
            Cita cita = buscarCita(idCita);
            Solicitud solicitud = buscar(idCita);
            if (solicitud == null) {
                mensaje(FacesMessage.SEVERITY_WARN, "Solicitud no disponible", "La solicitud ya fue atendida o no existe.");
            } else if (solicitud.isVencida()) {
                mensaje(FacesMessage.SEVERITY_WARN, "Solicitud vencida", "La fecha y hora de esta solicitud ya pasaron. Puede rechazarla.");
            } else if (ServiceFacadeLocator.getInstanceFacadeCita().aceptarSolicitud(idCita, loginUI.getUsuario().getId())) {
                notificarSolicitud(cita, true);
                mensaje(FacesMessage.SEVERITY_INFO, "Solicitud aceptada", "La cita de " + solicitud.getCliente() + " ya aparece en la agenda.");
            } else {
                mensaje(FacesMessage.SEVERITY_WARN, "Solicitud no disponible", "La solicitud ya fue atendida por otro administrador.");
            }
        } catch (Exception e) {
            e.printStackTrace();
            mensaje(FacesMessage.SEVERITY_ERROR, "Error", "No se pudo aceptar la solicitud. Intente nuevamente.");
        }
        cargarSolicitudes();
    }

    public void rechazar(Integer idCita) {
        try {
            Cita cita = buscarCita(idCita);
            Solicitud solicitud = buscar(idCita);
            if (solicitud == null) {
                mensaje(FacesMessage.SEVERITY_WARN, "Solicitud no disponible", "La solicitud ya fue atendida o no existe.");
            } else if (ServiceFacadeLocator.getInstanceFacadeCita().rechazarSolicitud(idCita)) {
                notificarSolicitud(cita, false);
                mensaje(FacesMessage.SEVERITY_INFO, "Solicitud rechazada", "Se eliminó la solicitud de " + solicitud.getCliente() + ".");
            } else {
                mensaje(FacesMessage.SEVERITY_WARN, "Solicitud no disponible", "La solicitud ya fue atendida por otro administrador.");
            }
        } catch (Exception e) {
            e.printStackTrace();
            mensaje(FacesMessage.SEVERITY_ERROR, "Error", "No se pudo rechazar la solicitud. Intente nuevamente.");
        }
        cargarSolicitudes();
    }

    private Solicitud buscar(Integer idCita) {
        for (Solicitud solicitud : solicitudes) {
            if (solicitud.getId().equals(idCita)) {
                return solicitud;
            }
        }
        return null;
    }

    private void mensaje(FacesMessage.Severity severidad, String titulo, String detalle) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(severidad, titulo, detalle));
    }

    private String unirNombre(String nombre, String apellidoP, String apellidoM) {
        StringBuilder completo = new StringBuilder(nombre == null ? "" : nombre);
        if (apellidoP != null && !apellidoP.isBlank()) {
            completo.append(" ").append(apellidoP);
        }
        if (apellidoM != null && !apellidoM.isBlank()) {
            completo.append(" ").append(apellidoM);
        }
        return completo.toString().trim();
    }

    public List<Solicitud> getSolicitudes() {
        return solicitudes;
    }

    public static class Solicitud implements Serializable {
        private final Integer id;
        private final String cliente;
        private final String telefono;
        private final String correo;
        private final String empleado;
        private final String servicios;
        private final BigDecimal precio;
        private final LocalDateTime inicio;
        private final LocalDateTime fin;
        private final boolean vencida;

        public Solicitud(Integer id, String cliente, String telefono, String correo, String empleado, String servicios, BigDecimal precio, LocalDateTime inicio, LocalDateTime fin, boolean vencida) {
            this.id = id;
            this.cliente = cliente;
            this.telefono = telefono;
            this.correo = correo;
            this.empleado = empleado;
            this.servicios = servicios;
            this.precio = precio;
            this.inicio = inicio;
            this.fin = fin;
            this.vencida = vencida;
        }

        public Integer getId() {
            return id;
        }

        public String getCliente() {
            return cliente;
        }

        public String getTelefono() {
            return telefono;
        }

        public String getCorreo() {
            return correo;
        }

        public String getEmpleado() {
            return empleado;
        }

        public String getServicios() {
            return servicios;
        }

        public String getPrecio() {
            return String.format(Locale.US, "$%,.2f", precio);
        }

        public String getFechaTexto() {
            return inicio.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        }

        public String getHorario() {
            DateTimeFormatter formato = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
            return inicio.format(formato) + " - " + fin.format(formato);
        }

        public boolean isVencida() {
            return vencida;
        }
    }
}
