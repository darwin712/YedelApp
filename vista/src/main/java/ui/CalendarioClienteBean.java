package ui;

import helper.notificacionCitasHelper;
import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import mx.desarrollo.entity.Cita;
import mx.desarrollo.entity.Estilista;
import mx.desarrollo.entity.Servicio;
import mx.desarrollo.integration.ServiceFacadeLocator;
import mx.desarrollo.persistence.persistence.HibernateUtil;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Named("calendarioClienteBean")
@ViewScoped
public class CalendarioClienteBean implements Serializable {

    @Inject
    private LoginBeanUI loginUI;

    private static final ZoneId zona = ZoneId.of("America/Tijuana");
    private static final Locale esp = new Locale("es", "MX");

    private LocalDate fechaReferencia;
    private List<DiaCliente> dias = new ArrayList<>();
    private List<CitaCliente> citas = new ArrayList<>();
    private CitaCliente citaSeleccionada;

    @PostConstruct
    public void init() {
        fechaReferencia = LocalDate.now(zona);
        cargarCitas();
        actualizarCalendario();
    }

    private void cargarCitas() {
        citas.clear();
        if (loginUI == null || loginUI.getCliente() == null || loginUI.getCliente().getId() == null) {
            return;
        }

        Map<Integer, Estilista> estilistas = new HashMap<>();
        for (Estilista estilista : ServiceFacadeLocator.getInstanceFacadeEstilista().findAll()) {
            estilistas.put(estilista.getId(), estilista);
        }

        Map<Integer, Servicio> servicios = new HashMap<>();
        for (Servicio servicio : ServiceFacadeLocator.getInstanceFacadeServicio().findAll()) {
            servicios.put(servicio.getId(), servicio);
        }

        Map<Integer, List<Integer>> serviciosPorCita = obtenerServiciosPorCita();
        for (Cita cita : ServiceFacadeLocator.getInstanceFacadeCita().findAll()) {
            if (!loginUI.getCliente().getId().equals(cita.getIdCliente()) || cita.getFecha() == null || cita.getHoraInicio() == null) {
                continue;
            }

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

            Estilista estilista = estilistas.get(cita.getIdEstilista());
            String nombreEstilista = estilista == null ? "Empleado por asignar" : nombreCompleto(estilista);
            String nombreServicios = nombresServicios.isEmpty() ? "Servicio por confirmar" : String.join(", ", nombresServicios);
            LocalDateTime inicio = cita.getFecha().atTime(cita.getHoraInicio());
            LocalDateTime fin = inicio.plusMinutes(duracion <= 0 ? 60 : duracion);
            citas.add(new CitaCliente(cita.getId(), cita.getIdEstilista(), inicio, fin, nombreEstilista, nombreServicios, precio, cita.getEstado()));
        }
        citas.sort(Comparator.comparing(CitaCliente::getInicio));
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

    private String nombreCompleto(Estilista estilista) {
        StringBuilder nombre = new StringBuilder(estilista.getNombre() == null ? "" : estilista.getNombre());
        if (estilista.getApellidoP() != null && !estilista.getApellidoP().isBlank()) {
            nombre.append(" ").append(estilista.getApellidoP());
        }
        if (estilista.getApellidoM() != null && !estilista.getApellidoM().isBlank()) {
            nombre.append(" ").append(estilista.getApellidoM());
        }
        return nombre.toString().trim();
    }

    public void cancelarCitaSeleccionada() {
        if (citaSeleccionada == null || citaSeleccionada.getId() == null) {
            return;
        }

        Cita citaBD = null;
        for (Cita cita : ServiceFacadeLocator.getInstanceFacadeCita().findAll()) {
            if (citaSeleccionada.getId().equals(cita.getId())) {
                citaBD = cita;
                break;
            }
        }

        if (citaBD == null) {
            return;
        }

        ServiceFacadeLocator.getInstanceFacadeCita().eliminarCita(citaBD);

        Integer idEstilista = citaSeleccionada.getIdEstilista();
        String nombreCliente = (loginUI != null && loginUI.getCliente() != null && loginUI.getCliente().getNombre() != null)
                ? loginUI.getCliente().getNombre()
                : "Un cliente";
        String nombreEstilista = citaSeleccionada.getEstilista() != null ? citaSeleccionada.getEstilista() : "";
        String fecha = citaSeleccionada.getInicio().toLocalDate().toString();
        String horaInicio = citaSeleccionada.getInicio().toLocalTime().toString();

        String texto = nombreCliente + " canceló su cita del día" + fecha
                + " a las " + horaInicio
                + (nombreEstilista.isEmpty() ? "" : " (Estilista: " + nombreEstilista + ")");

        notificacionCitasHelper.registrarCancelacion(idEstilista, texto);

        cargarCitas();
        actualizarCalendario();
        citaSeleccionada = null;

        FacesContext.getCurrentInstance().addMessage(null,
                new FacesMessage(FacesMessage.SEVERITY_INFO, "Cita cancelada", "Tu cita ha sido cancelada correctamente."));
    }

    private void actualizarCalendario() {
        dias.clear();
        YearMonth mes = YearMonth.from(fechaReferencia);
        LocalDate inicio = mes.atDay(1);
        inicio = inicio.minusDays(inicio.getDayOfWeek().getValue() % 7);
        LocalDate hoy = LocalDate.now(zona);

        for (int i = 0; i < 42; i++) {
            LocalDate fecha = inicio.plusDays(i);
            List<CitaCliente> citasDia = new ArrayList<>();
            for (CitaCliente cita : citas) {
                if (cita.getInicio().toLocalDate().equals(fecha)) {
                    citasDia.add(cita);
                }
            }
            dias.add(new DiaCliente(fecha, fecha.equals(hoy), fecha.isBefore(hoy), fecha.getMonth().equals(mes.getMonth()), citasDia));
        }
    }

    public void anterior() {
        fechaReferencia = fechaReferencia.minusMonths(1);
        actualizarCalendario();
    }

    public void siguiente() {
        fechaReferencia = fechaReferencia.plusMonths(1);
        actualizarCalendario();
    }

    public void hoy() {
        fechaReferencia = LocalDate.now(zona);
        actualizarCalendario();
    }

    public String getTitulo() {
        String titulo = fechaReferencia.format(DateTimeFormatter.ofPattern("MMMM yyyy", esp));
        return titulo.substring(0, 1).toUpperCase(esp) + titulo.substring(1);
    }

    public List<DiaCliente> getDias() {
        return dias;
    }

    public CitaCliente getCitaSeleccionada() {
        return citaSeleccionada;
    }

    public void setCitaSeleccionada(CitaCliente citaSeleccionada) {
        this.citaSeleccionada = citaSeleccionada;
    }

    public static class DiaCliente implements Serializable {
        private final LocalDate fecha;
        private final boolean hoy;
        private final boolean pasado;
        private final boolean mesActual;
        private final List<CitaCliente> citas;

        public DiaCliente(LocalDate fecha, boolean hoy, boolean pasado, boolean mesActual, List<CitaCliente> citas) {
            this.fecha = fecha;
            this.hoy = hoy;
            this.pasado = pasado;
            this.mesActual = mesActual;
            this.citas = citas;
        }

        public int getNumero() {
            return fecha.getDayOfMonth();
        }

        public boolean isHoy() {
            return hoy;
        }

        public boolean isPasado() {
            return pasado;
        }

        public boolean isMesActual() {
            return mesActual;
        }

        public List<CitaCliente> getCitas() {
            return citas;
        }
    }

    public static class CitaCliente implements Serializable {
        private final Integer id;
        private final Integer idEstilista;
        private final LocalDateTime inicio;
        private final LocalDateTime fin;
        private final String estilista;
        private final String servicios;
        private final BigDecimal precio;
        private final String estado;

        public CitaCliente(Integer id, Integer idEstilista, LocalDateTime inicio, LocalDateTime fin, String estilista, String servicios, BigDecimal precio, String estado) {
            this.id = id;
            this.idEstilista = idEstilista;
            this.inicio = inicio;
            this.fin = fin;
            this.estilista = estilista;
            this.servicios = servicios;
            this.precio = precio;
            this.estado = estado == null || estado.isBlank() ? "Programada" : estado;
        }

        public Integer getId() {
            return id;
        }

        public Integer getIdEstilista() {
            return idEstilista;
        }

        public boolean isCancelable() {
            return !"Cancelada".equalsIgnoreCase(estado);
        }

        public LocalDateTime getInicio() {
            return inicio;
        }

        public String getHora() {
            return inicio.format(DateTimeFormatter.ofPattern("h:mm a", esp));
        }

        public String getFechaCompleta() {
            return inicio.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", esp));
        }

        public String getHorario() {
            return inicio.format(DateTimeFormatter.ofPattern("h:mm a", esp)) + " - " + fin.format(DateTimeFormatter.ofPattern("h:mm a", esp));
        }

        public String getEstilista() {
            return estilista;
        }

        public String getServicios() {
            return servicios;
        }

        public String getPrecio() {
            return String.format(Locale.US, "$%,.2f", precio);
        }

        public String getEstado() {
            return estado;
        }
    }
}
