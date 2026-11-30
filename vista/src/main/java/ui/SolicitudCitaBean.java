package ui;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.persistence.EntityManager;
import mx.desarrollo.entity.Cita;
import mx.desarrollo.entity.Estilista;
import mx.desarrollo.entity.Horario;
import mx.desarrollo.entity.Servicio;
import mx.desarrollo.integration.ServiceFacadeLocator;
import mx.desarrollo.persistence.persistence.HibernateUtil;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import helper.notificacionCitasHelper;
import helper.DispositivoHelper;

@Named("solicitudCita")
@ViewScoped
public class SolicitudCitaBean implements Serializable {

    private static final ZoneId zona = ZoneId.of("America/Tijuana");
    private static final Locale esp = new Locale("es", "MX");
    private static final int TOTAL_MIN = 720;

    @Inject
    private LoginBeanUI loginUI;

    private List<Estilista> estilistas = new ArrayList<>();
    private Integer idEstilista;
    private List<Servicio> listaServicios = new ArrayList<>();
    private List<Horario> horarios = new ArrayList<>();

    private List<Integer> idsServicios = new ArrayList<>();
    private Date fechaCita;
    private LocalTime horaInicio;
    private BigDecimal precioTotal = BigDecimal.ZERO;
    private int duracionTotal;

    private LocalDate fechaReferencia;
    private String vista = DispositivoHelper.esMovil() ? "TRES_DIAS" : "SEMANA";
    private List<Dia> dias = new ArrayList<>();
    private Bloque citaSeleccionada;

    @PostConstruct
    public void init() {
        fechaReferencia = LocalDate.now(zona);

        for (Estilista e : ServiceFacadeLocator.getInstanceFacadeEstilista().findAll()) {
            if (Boolean.TRUE.equals(e.getActivo())) {
                estilistas.add(e);
            }
        }
        actualizarCalendario();
    }

    private boolean esCliente() {
        return loginUI != null && "CLIENTE".equals(loginUI.getRol()) && loginUI.getCliente() != null && loginUI.getCliente().getId() != null;
    }

    public boolean isEstilistaSeleccionado() {
        return idEstilista != null
                && estilistas.stream().anyMatch(e -> idEstilista.equals(e.getId()));
    }

    public void onEstilistaChange() {
        limpiarFormulario();
        citaSeleccionada = null;

        listaServicios = new ArrayList<>();
        horarios = new ArrayList<>();

        if (isEstilistaSeleccionado()) {
            List<Servicio> servicios = ServiceFacadeLocator.getInstanceFacadeServicio().obtenerServiciosPorEstilista(idEstilista);

            if (servicios != null) {
                listaServicios = servicios;
            }

            List<Horario> listaHorarios = ServiceFacadeLocator.getInstanceFacadeHorario().obtenerPorEstilista(idEstilista);

            if (listaHorarios != null) {
                horarios = listaHorarios;
            }
        } else {
            idEstilista = null;
        }

        actualizarCalendario();
    }

    private int cantidadDias() {
        return switch (vista) {
            case "DIA" -> 1;
            case "TRES_DIAS" -> 3;
            default -> 7;
        };
    }

    private LocalDate inicioVista() {
        if ("SEMANA".equals(vista)) {
            return fechaReferencia.minusDays(fechaReferencia.getDayOfWeek().getValue() % 7);
        }

        return fechaReferencia;
    }

    private void actualizarCalendario() {
        dias = new ArrayList<>();

        LocalDate inicio = inicioVista();
        int cantidad = cantidadDias();

        List<Bloque> bloques = new ArrayList<>();

        if (isEstilistaSeleccionado() && esCliente()) {
            bloques = cargarBloques(inicio, inicio.plusDays(cantidad - 1));
        }

        LocalDate hoy = LocalDate.now(zona);

        for (int i = 0; i < cantidad; i++) {
            LocalDate fecha = inicio.plusDays(i);
            List<Bloque> citasDelDia = new ArrayList<>();

            for (Bloque bloque : bloques) {
                if (bloque.inicio.toLocalDate().equals(fecha) && bloque.visible()) {
                    citasDelDia.add(bloque);
                }
            }

            dias.add(new Dia(fecha, fecha.equals(hoy), fecha.isBefore(hoy), citasDelDia, bloquesFueraDeHorario(fecha)));
        }
    }

    private List<Bloque> cargarBloques(LocalDate desde, LocalDate hasta) {
        List<Bloque> bloques = new ArrayList<>();
        int idCliente = loginUI.getCliente().getId();

        EntityManager em = HibernateUtil.getEntityManager();

        try {
            @SuppressWarnings("unchecked")
            List<Object[]> filas = em.createNativeQuery(
                            "SELECT c.fecha, c.hora_inicio, c.id_cliente, COALESCE(SUM(s.duracion_min), 0), "
                                    + "c.estado, COALESCE(SUM(s.precio), 0), GROUP_CONCAT(s.nombre SEPARATOR ', ') "
                                    + "FROM cita c "
                                    + "LEFT JOIN cita_servicio cs ON cs.id_cita = c.id_cita "
                                    + "LEFT JOIN servicio s ON s.id_servicio = cs.id_servicio "
                                    + "WHERE c.id_estilista = :estilista "
                                    + "AND c.fecha BETWEEN :desde AND :hasta "
                                    + "AND c.hora_inicio IS NOT NULL "
                                    + "AND (c.estado IS NULL OR LOWER(c.estado) <> 'cancelada') "
                                    + "GROUP BY c.id_cita, c.fecha, c.hora_inicio, c.id_cliente, c.estado"
                    )
                    .setParameter("estilista", idEstilista)
                    .setParameter("desde", desde)
                    .setParameter("hasta", hasta)
                    .getResultList();

            for (Object[] fila : filas) {
                LocalDateTime inicio = LocalDate.parse(fila[0].toString()).atTime(LocalTime.parse(fila[1].toString()));

                int duracion = ((Number) fila[3]).intValue();
                boolean propia = fila[2] != null && ((Number) fila[2]).intValue() == idCliente;
                LocalDateTime fin = inicio.plusMinutes(duracion > 0 ? duracion : 30);

                String estado = fila[4] == null || fila[4].toString().isBlank() ? "Programada" : fila[4].toString();
                BigDecimal precio = propia && fila[5] != null ? new BigDecimal(fila[5].toString()) : BigDecimal.ZERO;
                String servicios = propia && fila[6] != null ? fila[6].toString() : "";

                bloques.add(new Bloque(inicio, fin, propia, estado, servicios, precio));
            }
        } finally {
            if (em != null && em.isOpen()) {
                em.close();
            }
        }

        return bloques;
    }

    private String nombreDia(LocalDate fecha) {
        return switch (fecha.getDayOfWeek()) {
            case MONDAY -> "Lunes";
            case TUESDAY -> "Martes";
            case WEDNESDAY -> "Miércoles";
            case THURSDAY -> "Jueves";
            case FRIDAY -> "Viernes";
            case SATURDAY -> "Sábado";
            case SUNDAY -> "Domingo";
        };
    }

    private Horario horarioDe(LocalDate fecha) {
        String dia = nombreDia(fecha);

        for (Horario horario : horarios) {
            if (dia.equals(horario.getDiaSemana())) {
                return horario;
            }
        }

        return null;
    }

    private boolean horarioDisponible(LocalDate fecha, LocalTime inicio, LocalTime fin) {
        if (horarios.isEmpty()) {
            return true;
        }

        Horario horario = horarioDe(fecha);
        return horario != null && horario.getHoraInicio() != null && horario.getHoraFin() != null && !inicio.isBefore(horario.getHoraInicio()) && !fin.isAfter(horario.getHoraFin());
    }

    private List<String> bloquesFueraDeHorario(LocalDate fecha) {
        List<String> bloques = new ArrayList<>();

        if (!isEstilistaSeleccionado() || horarios.isEmpty()) {
            return bloques;
        }

        Horario horario = horarioDe(fecha);

        if (horario == null
                || horario.getHoraInicio() == null
                || horario.getHoraFin() == null) {
            bloques.add("top:0px;height:" + TOTAL_MIN + "px;");
            return bloques;
        }

        int inicio = Math.max(0, Math.min(TOTAL_MIN, horario.getHoraInicio().toSecondOfDay() / 60 - 480));

        int fin = Math.max(0, Math.min(TOTAL_MIN, horario.getHoraFin().toSecondOfDay() / 60 - 480));

        if (inicio > 0) {
            bloques.add("top:0px;height:" + inicio + "px;");
        }

        if (fin < TOTAL_MIN) {
            bloques.add("top:" + fin + "px;height:" + (TOTAL_MIN - fin) + "px;");
        }

        return bloques;
    }

    public void anterior() {
        fechaReferencia = fechaReferencia.minusDays(cantidadDias());
        actualizarCalendario();
    }

    public void siguiente() {
        fechaReferencia = fechaReferencia.plusDays(cantidadDias());
        actualizarCalendario();
    }

    public void hoy() {
        fechaReferencia = LocalDate.now(zona);
        actualizarCalendario();
    }

    public void cambiarVista(String nuevaVista) {
        if ("SEMANA".equals(nuevaVista) || "TRES_DIAS".equals(nuevaVista) || "DIA".equals(nuevaVista)) {
            vista = nuevaVista;
            actualizarCalendario();
        }
    }

    public void verCita(Bloque cita) {
        citaSeleccionada = cita != null && cita.isPropia() ? cita : null;
    }

    public Bloque getCitaSeleccionada() {
        return citaSeleccionada;
    }

    public String getVista() {
        return vista;
    }

    public String getTitulo() {
        String titulo;

        if ("DIA".equals(vista)) {
            titulo = fechaReferencia.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM yyyy", esp));
        } else {
            LocalDate inicio = inicioVista();
            LocalDate fin = inicio.plusDays(cantidadDias() - 1);

            titulo = inicio.format(DateTimeFormatter.ofPattern("d MMM", esp)) + " – " + fin.format(DateTimeFormatter.ofPattern("d MMM yyyy", esp));
        }

        return titulo.substring(0, 1).toUpperCase(esp) + titulo.substring(1);
    }

    public List<String> getHoras() {
        List<String> horas = new ArrayList<>();

        for (int i = 8; i < 20; i++) {
            horas.add(LocalTime.of(i, 0).format(DateTimeFormatter.ofPattern("h a", Locale.ENGLISH)));
        }
        return horas;
    }

    public String getEstiloCuadricula() {
        return "grid-template-columns: 60px repeat(" + dias.size() + ", 1fr);";
    }

    public void calcularTotales() {
        precioTotal = BigDecimal.ZERO;
        duracionTotal = 0;

        if (idsServicios == null || idsServicios.isEmpty()) {
            return;
        }

        for (Integer id : idsServicios) {
            for (Servicio servicio : listaServicios) {
                if (servicio.getId() != null && servicio.getId().equals(id)) {
                    if (servicio.getPrecio() != null) {
                        precioTotal = precioTotal.add(servicio.getPrecio());
                    }

                    if (servicio.getDuracionMin() != null) {
                        duracionTotal += servicio.getDuracionMin();
                    }

                    break;
                }
            }
        }
    }

    public void solicitar() {
        try {
            if (!esCliente()) {
                error("Su sesión no es válida.");
                return;
            }

            Integer idCliente = loginUI.getCliente().getId();

            if (!isEstilistaSeleccionado()) {
                error("Debe seleccionar un empleado.");
                return;
            }

            if (idsServicios == null || idsServicios.isEmpty()) {
                error("Debe seleccionar al menos un servicio.");
                return;
            }

            for (Integer id : idsServicios) {
                boolean servicioValido = listaServicios.stream().anyMatch(s -> s.getId() != null && s.getId().equals(id));

                if (!servicioValido) {
                    error("Hay un servicio que el empleado no ofrece.");
                    return;
                }
            }

            if (fechaCita == null) {
                error("Debe seleccionar la fecha.");
                return;
            }

            if (horaInicio == null) {
                error("Debe seleccionar la hora de inicio.");
                return;
            }

            calcularTotales();

            LocalDate fecha = fechaCita.toInstant().atZone(zona).toLocalDate();

            LocalTime fin = horaInicio.plusMinutes(duracionTotal);

            if (LocalDateTime.of(fecha, horaInicio).isBefore(LocalDateTime.now(zona))) {
                error("La fecha y hora no pueden ser anteriores al momento actual.");
                return;
            }

            if (horaInicio.isBefore(LocalTime.of(8, 0)) || fin.isBefore(horaInicio) || fin.isAfter(LocalTime.of(20, 0))) {
                error("El salón atiende de 8:00 a 20:00 hrs y la cita debe terminar dentro de ese horario.");
                return;
            }

            if (!horarioDisponible(fecha, horaInicio, fin)) {
                error("La cita está fuera del horario del empleado.");
                return;
            }

            var facade = ServiceFacadeLocator.getInstanceFacadeCita();

            if (facade.traslapeEstilista(idEstilista, fecha, horaInicio, fin, null)) {
                error("El empleado ya tiene una cita ocupada en ese horario.");
                return;
            }

            if (facade.traslapeCliente(idCliente, fecha, horaInicio, fin, null)) {
                error("Ya tienes una cita en ese horario.");
                return;
            }

            Cita cita = new Cita();
            cita.setIdCliente(idCliente);
            cita.setIdEstilista(idEstilista);
            cita.setFecha(fecha);
            cita.setHoraInicio(horaInicio);
            cita.setEstado("Pendiente");

            facade.guardarCitaConServicios(cita, idsServicios);
            String nombreSolicitante = loginUI.getCliente().getNombre() == null ? "Un cliente" : loginUI.getCliente().getNombre();
            notificacionCitasHelper.notificarEstilista(idEstilista, "CITA", "Nueva solicitud de cita", nombreSolicitante + " solicitó una cita para el " + notificacionCitasHelper.describir(fecha, horaInicio) + ".");

            limpiarFormulario();
            actualizarCalendario();

            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_INFO, "Solicitud enviada", "Tu cita quedó pendiente de aceptación por el empleado."));
        } catch (Exception e) {
            e.printStackTrace();
            error("No se pudo enviar la solicitud. Intente nuevamente.");
        }
    }

    private void limpiarFormulario() {
        idsServicios = new ArrayList<>();
        fechaCita = null;
        horaInicio = null;
        precioTotal = BigDecimal.ZERO;
        duracionTotal = 0;
    }

    private void error(String detalle) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", detalle));
    }

    public Date getFechaMinima() {
        return Date.from(LocalDate.now(zona).atStartOfDay(zona).toInstant());
    }

    public String getNombreEstilista() {
        for (Estilista estilista : estilistas) {
            if (idEstilista != null && idEstilista.equals(estilista.getId())) {
                return (estilista.getNombre() == null ? "" : estilista.getNombre()) + " " + (estilista.getApellidoP() == null ? "" : estilista.getApellidoP()) + " " + (estilista.getApellidoM() == null ? "" : estilista.getApellidoM());
            }
        }
        return "";
    }

    public List<Estilista> getEstilistas() {
        return estilistas;
    }

    public Integer getIdEstilista() {
        return idEstilista;
    }

    public void setIdEstilista(Integer idEstilista) {
        this.idEstilista = idEstilista;
    }

    public List<Servicio> getListaServicios() {
        return listaServicios;
    }

    public List<Integer> getIdsServicios() {
        return idsServicios;
    }

    public void setIdsServicios(List<Integer> idsServicios) {
        this.idsServicios = idsServicios;
    }

    public Date getFechaCita() {
        return fechaCita;
    }

    public void setFechaCita(Date fechaCita) {
        this.fechaCita = fechaCita;
    }

    public LocalTime getHoraInicio() {
        return horaInicio;
    }

    public void setHoraInicio(LocalTime horaInicio) {
        this.horaInicio = horaInicio;
    }

    public BigDecimal getPrecioTotal() {
        return precioTotal;
    }

    public int getDuracionTotal() {
        return duracionTotal;
    }

    public List<Dia> getDias() {
        return dias;
    }

    public static class Dia implements Serializable {
        private final LocalDate fecha;
        private final boolean hoy;
        private final boolean pasado;
        private final List<Bloque> citas;
        private final List<String> fueraDeHorario;

        public Dia(LocalDate fecha, boolean hoy, boolean pasado, List<Bloque> citas, List<String> fueraDeHorario) {
            this.fecha = fecha;
            this.hoy = hoy;
            this.pasado = pasado;
            this.citas = citas;
            this.fueraDeHorario = fueraDeHorario;
        }

        public String getNombreDia() {
            return fecha.getDayOfWeek().getDisplayName(TextStyle.SHORT, esp).replace(".", "");
        }

        public int getNumero() {
            return fecha.getDayOfMonth();
        }

        public boolean isFinDeSemana() {
            DayOfWeek dia = fecha.getDayOfWeek();
            return dia == DayOfWeek.SATURDAY || dia == DayOfWeek.SUNDAY;
        }

        public boolean isHoy() {
            return hoy;
        }

        public boolean isPasado() {
            return pasado;
        }

        public List<Bloque> getCitas() {
            return citas;
        }

        public List<String> getFueraDeHorario() {
            return fueraDeHorario;
        }
    }

    public static class Bloque implements Serializable {
        private final LocalDateTime inicio;
        private final LocalDateTime fin;
        private final boolean propia;
        private final String estado;
        private final String servicios;
        private final BigDecimal precio;

        public Bloque(LocalDateTime inicio, LocalDateTime fin, boolean propia, String estado, String servicios, BigDecimal precio) {
            this.inicio = inicio;
            this.fin = fin;
            this.propia = propia;
            this.estado = estado;
            this.servicios = servicios;
            this.precio = precio;
        }

        private long min(LocalDateTime momento) {
            return ChronoUnit.MINUTES.between(inicio.toLocalDate().atTime(8, 0), momento);
        }

        boolean visible() {
            return min(fin) > 0 && min(inicio) < TOTAL_MIN;
        }

        public boolean isPropia() {
            return propia;
        }

        public String getEstilo() {
            long desde = Math.max(0, min(inicio));
            long hasta = Math.min(TOTAL_MIN, min(fin));
            long alto = Math.max(22, hasta - desde);

            return "top:" + desde + "px;height:" + alto + "px;left:0%;width:100%;";
        }

        public String getRango() {
            DateTimeFormatter formato = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
            return inicio.format(formato) + " - " + fin.format(formato);
        }

        public String getHorario() {
            return getRango();
        }

        public String getFechaCompleta() {
            return inicio.format(DateTimeFormatter.ofPattern("d 'de' MMMM yyyy", esp));
        }

        public String getServicios() {
            return servicios == null || servicios.isBlank() ? "Sin servicios" : servicios;
        }

        public String getPrecio() {
            return String.format(Locale.US, "$%,.2f", precio);
        }

        public String getEstado() {
            return estado;
        }
    }
}