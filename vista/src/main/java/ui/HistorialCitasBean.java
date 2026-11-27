package ui;

import jakarta.annotation.PostConstruct;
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
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Named("historialCitasBean")
@ViewScoped
public class HistorialCitasBean implements Serializable {

    @Inject
    private LoginBeanUI loginUI;

    private static final ZoneId zona = ZoneId.of("America/Tijuana");
    private static final Locale esp = new Locale("es", "MX");

    private Integer clienteSeleccionado = 0;
    private Integer estilistaSeleccionado = 0;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private List<Cliente> clientes = new ArrayList<>();
    private List<Estilista> estilistas = new ArrayList<>();
    private List<CitaHistorial> historial = new ArrayList<>();
    private boolean principal;

    @PostConstruct
    public void init() {
        LocalDate hoy = LocalDate.now(zona);
        fechaInicio = hoy.withDayOfMonth(1);
        fechaFin = hoy;
        principal = loginUI != null && loginUI.isPrincipal();
        estilistas = ServiceFacadeLocator.getInstanceFacadeEstilista().findAll();
        estilistas.sort(Comparator.comparing(this::nombreEstilista, String.CASE_INSENSITIVE_ORDER));
        if (!principal) {
            estilistaSeleccionado = loginUI == null || loginUI.getIdEstilista() == null ? -1 : loginUI.getIdEstilista();
        }
        clientes = ServiceFacadeLocator.getInstanceFacadeCliente().findAll();
        clientes.sort(Comparator.comparing(this::nombreCliente, String.CASE_INSENSITIVE_ORDER));
        cargarHistorial();
    }

    public void cargarHistorial() {
        historial.clear();
        if (!principal) {
            estilistaSeleccionado = loginUI == null || loginUI.getIdEstilista() == null ? -1 : loginUI.getIdEstilista();
        }
        Map<Integer, Cliente> mapaClientes = new HashMap<>();
        for (Cliente cliente : clientes) {
            mapaClientes.put(cliente.getId(), cliente);
        }

        Map<Integer, String> mapaEstilistas = new HashMap<>();
        for (Estilista estilista : ServiceFacadeLocator.getInstanceFacadeEstilista().findAll()) {
            mapaEstilistas.put(estilista.getId(), nombreEstilista(estilista));
        }

        Map<Integer, Servicio> mapaServicios = new HashMap<>();
        for (Servicio servicio : ServiceFacadeLocator.getInstanceFacadeServicio().findAll()) {
            mapaServicios.put(servicio.getId(), servicio);
        }
        Map<Integer, List<Integer>> serviciosPorCita = obtenerServiciosPorCita();

        for (Cita cita : ServiceFacadeLocator.getInstanceFacadeCita().findAll()) {
            if (cita.getFecha() == null || cita.getHoraInicio() == null || cita.getFecha().isAfter(LocalDate.now(zona))) {
                continue;
            }
            if (clienteSeleccionado != null && clienteSeleccionado > 0 && !clienteSeleccionado.equals(cita.getIdCliente())) {
                continue;
            }
            if (estilistaSeleccionado == null || estilistaSeleccionado < 0
                    || estilistaSeleccionado > 0 && !estilistaSeleccionado.equals(cita.getIdEstilista())) {
                continue;
            }
            if (fechaInicio != null && cita.getFecha().isBefore(fechaInicio)) {
                continue;
            }
            if (fechaFin != null && cita.getFecha().isAfter(fechaFin)) {
                continue;
            }

            Cliente cliente = mapaClientes.get(cita.getIdCliente());
            String nombre = cliente == null ? cita.getNombreCliente() : nombreCliente(cliente);
            if (nombre == null || nombre.isBlank()) {
                nombre = "Cliente no registrado";
            }

            List<String> servicios = new ArrayList<>();
            for (Integer idServicio : serviciosPorCita.getOrDefault(cita.getId(), new ArrayList<>())) {
                Servicio servicio = mapaServicios.get(idServicio);
                if (servicio != null) {
                    servicios.add(servicio.getNombre());
                }
            }

            String empleado = mapaEstilistas.getOrDefault(cita.getIdEstilista(), "Empleado no disponible");
            String estado = cita.getEstado() == null || cita.getEstado().isBlank() ? "Registrada" : cita.getEstado();
            historial.add(new CitaHistorial(cita.getId(), cita.getFecha(), cita.getHoraInicio().format(DateTimeFormatter.ofPattern("h:mm a", esp)), nombre, empleado, servicios.isEmpty() ? "Sin servicios" : String.join(", ", servicios), estado));
        }

        historial.sort(Comparator.comparing(CitaHistorial::getFecha).reversed().thenComparing(CitaHistorial::getHora).reversed());
    }

    public void limpiarFiltros() {
        LocalDate hoy = LocalDate.now(zona);
        clienteSeleccionado = 0;
        estilistaSeleccionado = principal ? 0 : loginUI.getIdEstilista() == null ? -1 : loginUI.getIdEstilista();
        fechaInicio = hoy.withDayOfMonth(1);
        fechaFin = hoy;
        cargarHistorial();
    }

    private Map<Integer, List<Integer>> obtenerServiciosPorCita() {
        Map<Integer, List<Integer>> mapa = new HashMap<>();
        EntityManager em = HibernateUtil.getEntityManager();
        try {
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

    public String nombreCliente(Cliente cliente) {
        if (cliente == null) {
            return "";
        }
        return unirNombre(cliente.getNombre(), cliente.getApellidoP(), cliente.getApellidoM());
    }

    public String nombreEstilista(Estilista estilista) {
        return unirNombre(estilista.getNombre(), estilista.getApellidoP(), estilista.getApellidoM());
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

    public Integer getClienteSeleccionado() {
        return clienteSeleccionado;
    }

    public void setClienteSeleccionado(Integer clienteSeleccionado) {
        this.clienteSeleccionado = clienteSeleccionado;
    }

    public LocalDate getFechaInicio() {
        return fechaInicio;
    }

    public void setFechaInicio(LocalDate fechaInicio) {
        this.fechaInicio = fechaInicio;
    }

    public LocalDate getFechaFin() {
        return fechaFin;
    }

    public void setFechaFin(LocalDate fechaFin) {
        this.fechaFin = fechaFin;
    }

    public List<Cliente> getClientes() {
        return clientes;
    }

    public Integer getEstilistaSeleccionado() {
        return estilistaSeleccionado;
    }

    public void setEstilistaSeleccionado(Integer estilistaSeleccionado) {
        this.estilistaSeleccionado = estilistaSeleccionado;
    }

    public List<Estilista> getEstilistas() {
        return estilistas;
    }

    public boolean isPrincipal() {
        return principal;
    }

    public String getEmpleadoActual() {
        for (Estilista estilista : estilistas) {
            if (estilista.getId().equals(estilistaSeleccionado)) {
                return nombreEstilista(estilista);
            }
        }
        return "Empleado sin asignar";
    }

    public List<CitaHistorial> getHistorial() {
        return historial;
    }

    public static class CitaHistorial implements Serializable {
        private final Integer id;
        private final LocalDate fecha;
        private final String hora;
        private final String cliente;
        private final String empleado;
        private final String servicios;
        private final String estado;

        public CitaHistorial(Integer id, LocalDate fecha, String hora, String cliente, String empleado, String servicios, String estado) {
            this.id = id;
            this.fecha = fecha;
            this.hora = hora;
            this.cliente = cliente;
            this.empleado = empleado;
            this.servicios = servicios;
            this.estado = estado;
        }

        public Integer getId() {
            return id;
        }

        public LocalDate getFecha() {
            return fecha;
        }

        public String getFechaTexto() {
            return fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        }

        public String getHora() {
            return hora;
        }

        public String getCliente() {
            return cliente;
        }

        public String getEmpleado() {
            return empleado;
        }

        public String getServicios() {
            return servicios;
        }

        public String getEstado() {
            return estado;
        }
    }
}
