package ui;

import helper.notificacionCitasHelper;
import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.persistence.EntityManager;
import mx.desarrollo.entity.Cita;
import mx.desarrollo.entity.Estilista;
import mx.desarrollo.entity.Servicio;
import mx.desarrollo.integration.ServiceFacadeLocator;
import mx.desarrollo.persistence.persistence.HibernateUtil;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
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
    private String vista = "MES";
    private Integer estilistaSeleccionado = 0;
    private List<SelectItem> opcionesEstilistas = new ArrayList<>();
    private List<DiaCliente> dias = new ArrayList<>();
    private List<CitaCliente> citas = new ArrayList<>();
    private CitaCliente citaSeleccionada;

    @PostConstruct
    public void init() {
        fechaReferencia = LocalDate.now(zona);
        cargarOpcionesEstilistas();
        cargarCitas();
        actualizarCalendario();
    }

    private void cargarOpcionesEstilistas() {
        opcionesEstilistas.clear();
        List<Estilista> lista = new ArrayList<>();
        for (Estilista estilista : ServiceFacadeLocator.getInstanceFacadeEstilista().findAll()) {
            if (Boolean.TRUE.equals(estilista.getActivo())) {
                lista.add(estilista);
            }
        }
        lista.sort(Comparator.comparing(this::nombreCompleto, String.CASE_INSENSITIVE_ORDER));
        for (Estilista estilista : lista) {
            opcionesEstilistas.add(new SelectItem(estilista.getId(), nombreCompleto(estilista)));
        }
    }

    private void cargarCitas() {
        citas.clear();
        if (loginUI == null || loginUI.getCliente() == null || loginUI.getCliente().getId() == null) {
            return;
        }

        Integer idClienteActual = loginUI.getCliente().getId();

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
            if (cita.getFecha() == null || cita.getHoraInicio() == null) {
                continue;
            }
            if ("Cancelada".equalsIgnoreCase(cita.getEstado())) {
                continue;
            }

            boolean esPropia = idClienteActual.equals(cita.getIdCliente());

            if (estilistaSeleccionado == null || estilistaSeleccionado == 0) {
                if (!esPropia) {
                    continue;
                }
            } else {
                if (!estilistaSeleccionado.equals(cita.getIdEstilista())) {
                    continue;
                }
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

            citas.add(new CitaCliente(
                    cita.getId(),
                    cita.getIdEstilista(),
                    inicio,
                    fin,
                    nombreEstilista,
                    nombreServicios,
                    precio,
                    cita.getEstado(),
                    esPropia
            ));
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

    private void actualizarCalendario() {
        dias.clear();
        LocalDate hoy = LocalDate.now(zona);

        if ("MES".equals(vista)) {
            YearMonth mes = YearMonth.from(fechaReferencia);
            LocalDate inicio = mes.atDay(1);
            inicio = inicio.minusDays(inicio.getDayOfWeek().getValue() % 7);

            for (int i = 0; i < 42; i++) {
                LocalDate fecha = inicio.plusDays(i);
                dias.add(new DiaCliente(fecha, fecha.equals(hoy), fecha.isBefore(hoy), fecha.getMonth().equals(mes.getMonth()), obtenerCitasDia(fecha)));
            }
        } else {
            int totalDias = "SEMANA".equals(vista) ? 7 : ("TRES_DIAS".equals(vista) ? 3 : 1);
            LocalDate inicio = "SEMANA".equals(vista)
                    ? fechaReferencia.minusDays(fechaReferencia.getDayOfWeek().getValue() % 7)
                    : fechaReferencia;

            for (int i = 0; i < totalDias; i++) {
                LocalDate fecha = inicio.plusDays(i);
                dias.add(new DiaCliente(fecha, fecha.equals(hoy), fecha.isBefore(hoy), true, obtenerCitasDia(fecha)));
            }
        }
    }

    private List<CitaCliente> obtenerCitasDia(LocalDate fecha) {
        List<CitaCliente> citasDia = new ArrayList<>();
        for (CitaCliente cita : citas) {
            if (cita.getInicio().toLocalDate().equals(fecha)) {
                citasDia.add(cita);
            }
        }
        return citasDia;
    }

    public void cancelarCitaSeleccionada() {
        if (citaSeleccionada == null || citaSeleccionada.getId() == null) {
            return;
        }

        ServiceFacadeLocator.getInstanceFacadeCita().darDeBajaCita(citaSeleccionada.getId());

        Integer idEstilista = citaSeleccionada.getIdEstilista();
        String nombreCliente = (loginUI != null && loginUI.getCliente() != null && loginUI.getCliente().getNombre() != null)
                ? loginUI.getCliente().getNombre()
                : "Un cliente";
        String nombreEstilista = citaSeleccionada.getEstilista() != null ? citaSeleccionada.getEstilista() : "";
        String fecha = citaSeleccionada.getInicio().toLocalDate().toString();
        String horaInicio = citaSeleccionada.getInicio().toLocalTime().toString();

        String texto = nombreCliente + " canceló su cita del día " + fecha
                + " a las " + horaInicio
                + (nombreEstilista.isEmpty() ? "" : " (Estilista: " + nombreEstilista + ")");

        notificacionCitasHelper.registrarCancelacion(idEstilista, texto);

        cargarCitas();
        actualizarCalendario();
        citaSeleccionada = null;

        FacesContext.getCurrentInstance().addMessage(null,
                new FacesMessage(FacesMessage.SEVERITY_INFO, "Cita cancelada", "Tu cita ha sido cancelada correctamente."));
    }

    public void filtrarPorEstilista() {
        cargarCitas();
        actualizarCalendario();
    }

    public void cambiarVista(String nuevaVista) {
        this.vista = nuevaVista;
        actualizarCalendario();
    }

    public void anterior() {
        switch (vista) {
            case "SEMANA":
                fechaReferencia = fechaReferencia.minusWeeks(1);
                break;
            case "TRES_DIAS":
                fechaReferencia = fechaReferencia.minusDays(3);
                break;
            case "DIA":
                fechaReferencia = fechaReferencia.minusDays(1);
                break;
            default:
                fechaReferencia = fechaReferencia.minusMonths(1);
                break;
        }
        actualizarCalendario();
    }

    public void siguiente() {
        switch (vista) {
            case "SEMANA":
                fechaReferencia = fechaReferencia.plusWeeks(1);
                break;
            case "TRES_DIAS":
                fechaReferencia = fechaReferencia.plusDays(3);
                break;
            case "DIA":
                fechaReferencia = fechaReferencia.plusDays(1);
                break;
            default:
                fechaReferencia = fechaReferencia.plusMonths(1);
                break;
        }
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

    public boolean isVistaMes() {
        return "MES".equals(vista);
    }

    public String getVista() {
        return vista;
    }

    public String getEstiloCuadricula() {
        if (isVistaMes()) {
            return "";
        }
        int columnas = "SEMANA".equals(vista) ? 7 : ("TRES_DIAS".equals(vista) ? 3 : 1);
        return "grid-template-columns: 68px repeat(" + columnas + ", minmax(110px, 1fr));";
    }

    public List<String> getHoras() {
        List<String> listaHoras = new ArrayList<>();
        for (int h = 8; h <= 19; h++) {
            listaHoras.add(LocalTime.of(h, 0).format(DateTimeFormatter.ofPattern("h:mm a", esp)));
        }
        return listaHoras;
    }

    public Integer getEstilistaSeleccionado() {
        return estilistaSeleccionado;
    }

    public void setEstilistaSeleccionado(Integer estilistaSeleccionado) {
        this.estilistaSeleccionado = estilistaSeleccionado;
    }

    public List<SelectItem> getOpcionesEstilistas() {
        return opcionesEstilistas;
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

        public String getEtiqueta() {
            String diaSemana = fecha.getDayOfWeek().getDisplayName(TextStyle.SHORT, esp);
            diaSemana = diaSemana.substring(0, 1).toUpperCase(esp) + diaSemana.substring(1);
            return diaSemana + " " + fecha.getDayOfMonth();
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
        private final boolean propia;

        public CitaCliente(Integer id, Integer idEstilista, LocalDateTime inicio, LocalDateTime fin, String estilista, String servicios, BigDecimal precio, String estado, boolean propia) {
            this.id = id;
            this.idEstilista = idEstilista;
            this.inicio = inicio;
            this.fin = fin;
            this.estilista = estilista;
            this.servicios = servicios;
            this.precio = precio;
            this.estado = estado == null || estado.isBlank() ? "Programada" : estado;
            this.propia = propia;
        }

        public Integer getId() {
            return id;
        }

        public Integer getIdEstilista() {
            return idEstilista;
        }

        public LocalDateTime getInicio() {
            return inicio;
        }

        public boolean isPropia() {
            return propia;
        }

        public boolean isCancelable() {
            return propia && inicio.isAfter(LocalDateTime.now(zona)) && !"Cancelada".equalsIgnoreCase(estado);
        }

        public String getHora() {
            return inicio.format(DateTimeFormatter.ofPattern("h:mm a", esp));
        }

        public String getRangoHoras() {
            return inicio.format(DateTimeFormatter.ofPattern("h:mm", esp)) + "-" + fin.format(DateTimeFormatter.ofPattern("h:mm a", esp));
        }

        public String getEstiloPosicion() {
            long minutosDesdeOcho = ChronoUnit.MINUTES.between(LocalTime.of(8, 0), inicio.toLocalTime());
            long duracionMin = Math.max(25, ChronoUnit.MINUTES.between(inicio, fin));
            long top = Math.max(0, minutosDesdeOcho);
            return "top:" + top + "px; height:" + duracionMin + "px; left:2px; right:2px;";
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