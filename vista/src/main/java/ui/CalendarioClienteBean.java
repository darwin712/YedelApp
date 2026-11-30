
package ui;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.faces.model.SelectItem;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import mx.desarrollo.entity.Horario;
import org.primefaces.PrimeFaces;
import java.util.Optional;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import helper.notificacionCitasHelper;

import mx.desarrollo.entity.Cita;
import mx.desarrollo.entity.Estilista;
import mx.desarrollo.entity.Servicio;
import mx.desarrollo.integration.ServiceFacadeLocator;
import mx.desarrollo.persistence.persistence.HibernateUtil;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import helper.DispositivoHelper;

@Named("calendarioClienteBean")
@ViewScoped
public class CalendarioClienteBean implements Serializable {

    @Inject
    private LoginBeanUI loginUI;

    private static final ZoneId zona = ZoneId.of("America/Tijuana");
    private static final Locale esp = new Locale("es", "MX");

    private LocalDate fechaReferencia;
    private CalendarioCitasBean.Vista vista = DispositivoHelper.esMovil() ? CalendarioCitasBean.Vista.TRES_DIAS : CalendarioCitasBean.Vista.SEMANA;
    private Integer estilistaSeleccionado = 0;
    private List<SelectItem> opcionesEstilistas = new ArrayList<>();
    private List<DiaCliente> dias = new ArrayList<>();
    private List<CitaCliente> citas = new ArrayList<>();
    private CitaCliente citaSeleccionada;
    private boolean editando;
    private Integer edicionEstilista;
    private List<Integer> edicionServicios = new ArrayList<>();
    private LocalDate edicionFecha;
    private LocalTime edicionHora;
    private BigDecimal edicionPrecio = BigDecimal.ZERO;
    private int edicionDuracion = 0;
    private List<Servicio> edicionListaServicios = new ArrayList<>();

    @PostConstruct
    public void init() {
        fechaReferencia = LocalDate.now(zona);
        if (esCliente()) {
            for (Estilista estilista : ServiceFacadeLocator.getInstanceFacadeEstilista().findAll()) {
                if (Boolean.TRUE.equals(estilista.getActivo())) {
                    opcionesEstilistas.add(new SelectItem(estilista.getId(), nombreCompleto(estilista)));
                }
            }
        }
        actualizarCalendario();
    }

    private boolean esCliente() {
        return loginUI != null && "CLIENTE".equals(loginUI.getRol())
                && loginUI.getCliente() != null && loginUI.getCliente().getId() != null;
    }

    private void cargarCitas(LocalDate desde, LocalDate hasta) {
        citas.clear();
        if (!esCliente()) {
            return;
        }
        Integer idCliente = loginUI.getCliente().getId();
        Integer idEstilista = estilistaSeleccionado;
        if (idEstilista == null || (idEstilista != 0 && opcionesEstilistas.stream().noneMatch(opcion -> idEstilista.equals(opcion.getValue())))) {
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

        List<Cita> propias;
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            TypedQuery<Cita> consulta = em.createQuery("SELECT c FROM Cita c WHERE c.idCliente = :cliente AND c.fecha BETWEEN :desde AND :hasta "
                            + (idEstilista == 0 ? "" : "AND c.idEstilista = :estilista"), Cita.class)
                    .setParameter("cliente", idCliente).setParameter("desde", desde).setParameter("hasta", hasta);
            if (idEstilista != 0) {
                consulta.setParameter("estilista", idEstilista);
            }
            propias = consulta.getResultList();
        } finally {
            em.close();
        }

        Map<Integer, List<Integer>> serviciosPorCita = obtenerServiciosPorCita(idCliente, desde, hasta);
        for (Cita cita : propias) {
            if (cita.getHoraInicio() == null) {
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

            citas.add(new CitaCliente(cita.getId(), cita.getIdEstilista(), inicio, fin,
                    nombreEstilista, nombreServicios, precio, cita.getEstado()));
        }

        if (idEstilista != 0) {
            cargarOcupados(idCliente, idEstilista, desde, hasta);
        }

        citas.sort(Comparator.comparing(CitaCliente::getInicio));
    }

    private void cargarOcupados(Integer cliente, Integer estilista, LocalDate desde, LocalDate hasta) {
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            List<Object[]> filas = em.createNativeQuery(
                            "SELECT c.fecha, c.hora_inicio, SUM(s.duracion_min) FROM cita c "
                                    + "LEFT JOIN cita_servicio cs ON cs.id_cita = c.id_cita "
                                    + "LEFT JOIN servicio s ON s.id_servicio = cs.id_servicio "
                                    + "WHERE c.id_estilista = :estilista AND c.fecha BETWEEN :desde AND :hasta "
                                    + "AND c.hora_inicio IS NOT NULL AND (c.id_cliente IS NULL OR c.id_cliente <> :cliente) "
                                    + "AND (c.estado IS NULL OR LOWER(c.estado) <> 'cancelada') "
                                    + "GROUP BY c.id_cita, c.fecha, c.hora_inicio")
                    .setParameter("estilista", estilista).setParameter("cliente", cliente)
                    .setParameter("desde", desde).setParameter("hasta", hasta).getResultList();

            for (Object[] fila : filas) {
                LocalDateTime inicio = LocalDate.parse(fila[0].toString()).atTime(LocalTime.parse(fila[1].toString()));
                int duracion = fila[2] == null ? 0 : ((Number) fila[2]).intValue();

                citas.add(new CitaCliente(null, estilista, inicio,
                        inicio.plusMinutes(duracion > 0 ? duracion : 60),
                        "", "", BigDecimal.ZERO, ""));
            }
        } finally {
            em.close();
        }
    }

    public List<CitaCliente> getProximasCitas() {
        if (!esCliente()) return new ArrayList<>();
        LocalDate hoy = LocalDate.now(zona);
        cargarCitas(hoy, hoy.plusMonths(6));
        return citas.stream()
                .filter(CitaCliente::isPropia)
                .filter(c -> !"Cancelada".equalsIgnoreCase(c.getEstado()))
                .collect(java.util.stream.Collectors.toList());
    }

    private Map<Integer, List<Integer>> obtenerServiciosPorCita(Integer cliente, LocalDate desde, LocalDate hasta) {
        Map<Integer, List<Integer>> mapa = new HashMap<>();
        EntityManager em = HibernateUtil.getEntityManager();
        try {
            List<Object[]> filas = em.createNativeQuery("SELECT cs.id_cita, cs.id_servicio FROM cita_servicio cs "
                            + "JOIN cita c ON c.id_cita = cs.id_cita WHERE c.id_cliente = :cliente AND c.fecha BETWEEN :desde AND :hasta")
                    .setParameter("cliente", cliente).setParameter("desde", desde).setParameter("hasta", hasta).getResultList();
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
        YearMonth mes = YearMonth.from(fechaReferencia);
        LocalDate inicio = isVistaMes() ? mes.atDay(1) : fechaReferencia;
        if (isVistaMes() || vista == CalendarioCitasBean.Vista.SEMANA) {
            inicio = inicio.minusDays(inicio.getDayOfWeek().getValue() % 7);
        }
        int cantidad = isVistaMes() ? 42 : vista.getDias();
        cargarCitas(inicio, inicio.plusDays(cantidad - 1));

        citaSeleccionada = null;
        editando = false;

        LocalDate hoy = LocalDate.now(zona);

        for (int i = 0; i < cantidad; i++) {
            LocalDate fecha = inicio.plusDays(i);
            List<CitaCliente> citasDia = new ArrayList<>();
            for (CitaCliente cita : citas) {
                if (cita.getInicio().toLocalDate().equals(fecha) && (isVistaMes() || cita.isVisibleEnHoras())) {
                    citasDia.add(cita);
                }
            }
            if (!isVistaMes()) {
                asignarColumnas(citasDia);
            }
            dias.add(new DiaCliente(fecha, fecha.equals(hoy), fecha.isBefore(hoy), fecha.getMonth().equals(mes.getMonth()), citasDia));
        }
    }

    private void asignarColumnas(List<CitaCliente> citasDia) {
        List<LocalDateTime> finales = new ArrayList<>();
        List<CitaCliente> grupo = new ArrayList<>();
        for (CitaCliente cita : citasDia) {
            if (finales.stream().noneMatch(fin -> fin.isAfter(cita.inicio))) {
                grupo.clear();
                finales.clear();
            }
            int columna = 0;
            while (columna < finales.size() && finales.get(columna).isAfter(cita.inicio)) {
                columna++;
            }
            if (columna == finales.size()) {
                finales.add(cita.fin);
            } else {
                finales.set(columna, cita.fin);
            }
            cita.columna = columna;
            grupo.add(cita);
            for (CitaCliente item : grupo) {
                item.columnas = finales.size();
            }
        }
    }

    public void anterior() {
        fechaReferencia = isVistaMes() ? fechaReferencia.minusMonths(1) : fechaReferencia.minusDays(vista.getDias());
        actualizarCalendario();
    }

    public void siguiente() {
        fechaReferencia = isVistaMes() ? fechaReferencia.plusMonths(1) : fechaReferencia.plusDays(vista.getDias());
        actualizarCalendario();
    }

    public void hoy() {
        fechaReferencia = LocalDate.now(zona);
        actualizarCalendario();
    }

    public String getTitulo() {
        String titulo = fechaReferencia.format(DateTimeFormatter.ofPattern(
                vista == CalendarioCitasBean.Vista.DIA ? "d 'de' MMMM yyyy" : "MMMM yyyy", esp));
        return titulo.substring(0, 1).toUpperCase(esp) + titulo.substring(1);
    }

    public void cambiarVista(String nuevaVista) {
        vista = CalendarioCitasBean.Vista.valueOf(nuevaVista);
        actualizarCalendario();
    }

    public void filtrarPorEstilista() {
        actualizarCalendario();
    }

    public boolean isVistaMes() {
        return vista == CalendarioCitasBean.Vista.MES;
    }

    public String getVista() {
        return vista.name();
    }

    public String getEstiloCuadricula() {
        return isVistaMes() ? "" : "grid-template-columns:44px repeat(" + dias.size() + ", minmax(82px, 1fr));";
    }

    public List<String> getHoras() {
        List<String> horas = new ArrayList<>();
        for (int hora = 8; hora < 20; hora++) {
            horas.add(LocalTime.of(hora, 0).format(DateTimeFormatter.ofPattern("HH:mm")));
        }
        return horas;
    }

    public List<SelectItem> getOpcionesEstilistas() {
        return opcionesEstilistas;
    }

    public Integer getEstilistaSeleccionado() {
        return estilistaSeleccionado;
    }

    public void setEstilistaSeleccionado(Integer estilistaSeleccionado) {
        this.estilistaSeleccionado = estilistaSeleccionado;
    }

    public List<DiaCliente> getDias() {
        return dias;
    }

    public CitaCliente getCitaSeleccionada() {
        return citaSeleccionada;
    }

    public void setCitaSeleccionada(CitaCliente citaSeleccionada) {
        this.citaSeleccionada = esCliente() && citaSeleccionada != null && citaSeleccionada.isPropia() ? citaSeleccionada : null;
        this.editando = false;
    }

    public boolean isEditando() {
        return editando;
    }
    public Integer getEdicionEstilista() {
        return edicionEstilista;
    }
    public void setEdicionEstilista(Integer v) {
        this.edicionEstilista = v;
    }
    public List<Integer> getEdicionServicios() {
        return edicionServicios;
    }
    public void setEdicionServicios(List<Integer> v) {
        this.edicionServicios = v;
    }
    public LocalDate getEdicionFecha() {
        return edicionFecha;
    }
    public void setEdicionFecha(LocalDate v) {
        this.edicionFecha = v;
    }
    public LocalTime getEdicionHora() {
        return edicionHora;
    }
    public void setEdicionHora(LocalTime v) {
        this.edicionHora = v;
    }
    public BigDecimal getEdicionPrecio() {
        return edicionPrecio;
    }
    public int getEdicionDuracion() {
        return edicionDuracion;
    }
    public List<Servicio> getEdicionListaServicios() {
        return edicionListaServicios;
    }
    public LocalDate getFechaMinima() {
        return LocalDate.now(zona);
    }

    public void iniciarEdicion() {
        if (!esCliente() || citaSeleccionada == null || !citaSeleccionada.isModificable()) {
            errorEdicion("Esta cita ya no se puede modificar.");
            return;
        }
        edicionEstilista = citaSeleccionada.getIdEstilista();
        edicionFecha = citaSeleccionada.getInicio().toLocalDate();
        edicionHora = citaSeleccionada.getInicio().toLocalTime();
        cargarServiciosEdicion();
        edicionServicios = new ArrayList<>(obtenerServiciosPorCita(loginUI.getCliente().getId(), edicionFecha, edicionFecha).getOrDefault(citaSeleccionada.getId(), new ArrayList<>()));
        calcularTotalesEdicion();
        editando = true;
    }

    public void cancelarEdicion() {
        editando = false;
    }

    public void onEstilistaEdicionChange() {
        cargarServiciosEdicion();
        edicionServicios = new ArrayList<>();
        calcularTotalesEdicion();
    }

    private void cargarServiciosEdicion() {
        List<Servicio> lista = edicionEstilista == null ? null : ServiceFacadeLocator.getInstanceFacadeServicio().obtenerServiciosPorEstilista(edicionEstilista);
        edicionListaServicios = lista != null ? lista : new ArrayList<>();
    }

    public void calcularTotalesEdicion() {
        edicionPrecio = BigDecimal.ZERO;
        edicionDuracion = 0;
        for (Integer idSel : edicionServicios) {
            for (Servicio s : edicionListaServicios) {
                if (s.getId().equals(idSel)) {
                    if (s.getPrecio() != null) edicionPrecio = edicionPrecio.add(s.getPrecio());
                    if (s.getDuracionMin() != null) edicionDuracion += s.getDuracionMin();
                    break;
                }
            }
        }
    }

    public void guardarEdicion() {
        try {
            if (!esCliente() || citaSeleccionada == null || !citaSeleccionada.isModificable()) {
                errorEdicion("Esta cita ya no se puede modificar.");
                return;
            }
            Integer idCita = citaSeleccionada.getId();
            Integer idCliente = loginUI.getCliente().getId();
            edicionEstilista = citaSeleccionada.getIdEstilista();

            if (edicionEstilista == null) {
                errorEdicion("Debe seleccionar un empleado."); return;
            }
            if (edicionServicios == null || edicionServicios.isEmpty()) {
                errorEdicion("Debe seleccionar al menos un servicio."); return;
            }
            for (Integer id : edicionServicios) {
                if (edicionListaServicios.stream().noneMatch(s -> id.equals(s.getId()))) {
                    errorEdicion("Hay un servicio que el empleado no ofrece.");
                    return;
                }
            }
            if (edicionFecha == null) {
                errorEdicion("Debe seleccionar la fecha."); return;
            }
            if (edicionHora == null) {
                errorEdicion("Debe seleccionar la hora de inicio."); return;
            }

            calcularTotalesEdicion();
            LocalTime fin = edicionHora.plusMinutes(edicionDuracion);

            if (LocalDateTime.of(edicionFecha, edicionHora).isBefore(LocalDateTime.now(zona))) {
                errorEdicion("La fecha y hora no pueden ser anteriores al momento actual.");
                return;
            }
            if (edicionHora.isBefore(LocalTime.of(8, 0)) || fin.isBefore(edicionHora) || fin.isAfter(LocalTime.of(20, 0))) {
                errorEdicion("El salón atiende de 8:00 a 20:00 hrs y la cita debe terminar dentro de ese horario.");
                return;
            }
            if (!horarioDisponibleEdicion(edicionFecha, edicionHora, fin)) {
                errorEdicion("La cita está fuera del horario del empleado.");
                return;
            }

            var facade = ServiceFacadeLocator.getInstanceFacadeCita();
            if (facade.traslapeEstilista(edicionEstilista, edicionFecha, edicionHora, fin, idCita)) {
                errorEdicion("El empleado ya tiene una cita ocupada en ese horario.");
                return;
            }
            if (facade.traslapeCliente(idCliente, edicionFecha, edicionHora, fin, idCita)) {
                errorEdicion("Ya tienes otra cita en ese horario.");
                return;
            }

            Integer estilistaAnterior = citaSeleccionada.getIdEstilista();
            String anterior = citaSeleccionada.getFechaCompleta() + " (" + citaSeleccionada.getHorario() + ")";

            if (!facade.actualizarCitaCliente(idCita, idCliente, edicionEstilista, edicionFecha, edicionHora, edicionServicios)) {
                errorEdicion("No se pudo actualizar la cita.");
                return;
            }

            String nombreCliente = loginUI.getCliente().getNombre() != null ? loginUI.getCliente().getNombre() : "Un cliente";
            String texto = "El cliente " + nombreCliente + " modificó su cita del " + anterior + ". Nuevo horario: "
                    + edicionFecha.format(DateTimeFormatter.ofPattern("d 'de' MMMM yyyy", esp)) + " de "
                    + edicionHora.format(DateTimeFormatter.ofPattern("HH:mm")) + " a " + fin.format(DateTimeFormatter.ofPattern("HH:mm")) + ".";
            notificacionCitasHelper.notificarEstilista(edicionEstilista, "CITA", "Cita modificada", texto);
            if (estilistaAnterior != null && !estilistaAnterior.equals(edicionEstilista)) {
                notificacionCitasHelper.notificarEstilista(estilistaAnterior, "CITA", "Cita modificada", texto);
            }

            editando = false;
            actualizarCalendario();
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_INFO, "Cita modificada", "Tu cita se modificó correctamente."));
            PrimeFaces.current().ajax().addCallbackParam("errorOcurred", false);
        } catch (Exception e) {
            e.printStackTrace();
            errorEdicion("No se pudo modificar la cita.");
        }
    }

    private void errorEdicion(String detalle) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, "Error", detalle));
        PrimeFaces.current().ajax().addCallbackParam("errorOcurred", true);
    }

    private boolean horarioDisponibleEdicion(LocalDate fecha, LocalTime inicio, LocalTime fin) {
        List<Horario> horarios = ServiceFacadeLocator.getInstanceFacadeHorario().obtenerPorEstilista(edicionEstilista);
        if (horarios == null || horarios.isEmpty()){
            return true;
        }
        String dia = switch (fecha.getDayOfWeek()) {
            case MONDAY -> "Lunes";
            case TUESDAY -> "Martes";
            case WEDNESDAY -> "Miércoles";
            case THURSDAY -> "Jueves";
            case FRIDAY -> "Viernes";
            case SATURDAY -> "Sábado";
            case SUNDAY -> "Domingo";
        };
        for (Horario h : horarios) {
            if (dia.equals(h.getDiaSemana())) {
                return h.getHoraInicio() != null && h.getHoraFin() != null && !inicio.isBefore(h.getHoraInicio()) && !fin.isAfter(h.getHoraFin());
            }
        }
        return false;
    }

    public void cancelarCitaSeleccionada() {
        if (citaSeleccionada == null || !citaSeleccionada.isCancelable()) {
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(
                            FacesMessage.SEVERITY_WARN,
                            "No se pudo cancelar",
                            "La cita seleccionada no puede cancelarse."
                    ));
            return;
        }

        try {
            int idCita = citaSeleccionada.getId();
            Integer idEstilista = citaSeleccionada.getIdEstilista();

            String nombreCliente = (loginUI != null && loginUI.getCliente() != null && loginUI.getCliente().getNombre() != null) ? loginUI.getCliente().getNombre() : "Un cliente";

            String nombreEstilista = citaSeleccionada.getEstilista();
            String fecha = citaSeleccionada.getFechaCompleta();
            String horario = citaSeleccionada.getHorario();
            ServiceFacadeLocator.getInstanceFacadeCita().darDeBajaCita(idCita);

            String texto = "El cliente " + nombreCliente
                    + " ha cancelado una cita programada para el día "
                    + fecha + " en el horario de " + horario + ".";

            if (idEstilista != null) {
                notificacionCitasHelper.registrarCancelacion(idEstilista, texto);
            }
            actualizarCalendario();

            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(
                            FacesMessage.SEVERITY_INFO,
                            "Cita cancelada",
                            "La cita se canceló correctamente y se notificó al estilista."
                    ));

        } catch (Exception e) {
            FacesContext.getCurrentInstance().addMessage(null,
                    new FacesMessage(
                            FacesMessage.SEVERITY_ERROR,
                            "Error al cancelar",
                            "Ocurrió un problema al intentar cancelar la cita."
                    ));
        }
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
            return fecha.format(DateTimeFormatter.ofPattern("EEE d", esp));
        }

        public String getNombreDia() {
            return fecha.getDayOfWeek().getDisplayName(TextStyle.SHORT, esp).replace(".", "");
        }

        public boolean isSabado() {
            return fecha.getDayOfWeek() == DayOfWeek.SATURDAY;
        }

        public boolean isFinDeSemana() {
            return fecha.getDayOfWeek() == DayOfWeek.SATURDAY || fecha.getDayOfWeek() == DayOfWeek.SUNDAY;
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
        private int columna;
        private int columnas = 1;

        public CitaCliente(Integer id, Integer idEstilista, LocalDateTime inicio,
                           LocalDateTime fin, String estilista, String servicios,
                           BigDecimal precio, String estado) {
            this.id = id;
            this.idEstilista = idEstilista;
            this.inicio = inicio;
            this.fin = fin;
            this.estilista = estilista;
            this.servicios = servicios;
            this.precio = precio;
            this.estado = estado == null || estado.isBlank() ? "Programada" : estado;
        }

        public boolean isPropia() {
            return id != null;
        }

        public boolean isCancelable() {
            return isPropia()
                    && inicio != null
                    && inicio.isAfter(LocalDateTime.now(zona))
                    && !"Cancelada".equalsIgnoreCase(estado);
        }

        public boolean isModificable() {
            return isCancelable();
        }

        public Integer getId() {
            return id;
        }

        public Integer getIdEstilista() {
            return idEstilista;
        }

        private long minutos(LocalDateTime momento) {
            return ChronoUnit.MINUTES.between(inicio.toLocalDate().atTime(8, 0), momento);
        }

        public boolean isVisibleEnHoras() {
            return minutos(fin) > 0 && minutos(inicio) < 720;
        }

        public String getEstiloPosicion() {
            long desde = Math.max(0, minutos(inicio));
            long hasta = Math.min(720, minutos(fin));
            return String.format(Locale.ROOT, "top:%dpx;height:%dpx;left:%.4f%%;width:%.4f%%;",
                    desde, hasta - desde, 100.0 * columna / columnas, 100.0 / columnas);
        }

        public LocalDateTime getInicio() {
            return inicio;
        }

        public String getHora() {
            return inicio.format(DateTimeFormatter.ofPattern("h:mm a", esp));
        }

        public String getRangoHoras() {
            DateTimeFormatter formato = DateTimeFormatter.ofPattern("HH:mm");
            return inicio.format(formato) + "–" + fin.format(formato);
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
