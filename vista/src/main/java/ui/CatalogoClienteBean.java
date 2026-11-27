package ui;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import mx.desarrollo.entity.Administrador;
import mx.desarrollo.entity.Estilista;
import mx.desarrollo.entity.Horario;
import mx.desarrollo.entity.Servicio;
import mx.desarrollo.integration.ServiceFacadeLocator;

import java.io.Serializable;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Named("catalogoClienteBean")
@ViewScoped
public class CatalogoClienteBean implements Serializable {

    private List<Estilista> estilistas = new ArrayList<>();
    private List<Servicio> servicios = new ArrayList<>();
    private Integer estilistaSeleccionado;
    private Estilista estilistaActual;
    private Administrador administradorActual;
    private List<Horario> horarios = new ArrayList<>();

    @PostConstruct
    public void init() {
        for (Estilista estilista : ServiceFacadeLocator.getInstanceFacadeEstilista().findAll()) {
            if (Boolean.TRUE.equals(estilista.getActivo())) {
                estilistas.add(estilista);
            }
        }
        estilistas.sort(Comparator.comparing(this::nombreCompleto, String.CASE_INSENSITIVE_ORDER));
        if (!estilistas.isEmpty()) {
            estilistaSeleccionado = estilistas.get(0).getId();
            cargarServicios();
        }
    }

    public void cargarServicios() {
        estilistaActual = null;
        administradorActual = null;
        horarios = new ArrayList<>();
        servicios = new ArrayList<>();
        if (estilistaSeleccionado == null) {
            return;
        }
        for (Estilista estilista : estilistas) {
            if (estilistaSeleccionado.equals(estilista.getId())) {
                estilistaActual = estilista;
                break;
            }
        }
        for (Administrador administrador : ServiceFacadeLocator.getInstanceFacadeAdministrador().findAll()) {
            if (estilistaSeleccionado.equals(administrador.getIdEstilista())) {
                administradorActual = administrador;
                break;
            }
        }
        horarios = ServiceFacadeLocator.getInstanceFacadeHorario().obtenerPorEstilista(estilistaSeleccionado);
        Map<String, Integer> ordenDias = new HashMap<>();
        String[] dias = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};
        for (int i = 0; i < dias.length; i++) {
            ordenDias.put(dias[i], i);
        }
        horarios.sort(Comparator.comparing(horario -> ordenDias.getOrDefault(horario.getDiaSemana(), 8)));
        servicios = ServiceFacadeLocator.getInstanceFacadeServicio().obtenerServiciosPorEstilista(estilistaSeleccionado);
        servicios.sort(Comparator.comparing(Servicio::getNombre, String.CASE_INSENSITIVE_ORDER));
    }

    public String nombreCompleto(Estilista estilista) {
        if (estilista == null) {
            return "";
        }
        StringBuilder nombre = new StringBuilder(estilista.getNombre() == null ? "" : estilista.getNombre());
        if (estilista.getApellidoP() != null && !estilista.getApellidoP().isBlank()) {
            nombre.append(" ").append(estilista.getApellidoP());
        }
        if (estilista.getApellidoM() != null && !estilista.getApellidoM().isBlank()) {
            nombre.append(" ").append(estilista.getApellidoM());
        }
        return nombre.toString().trim();
    }

    public List<Estilista> getEstilistas() {
        return estilistas;
    }

    public List<Servicio> getServicios() {
        return servicios;
    }

    public Integer getEstilistaSeleccionado() {
        return estilistaSeleccionado;
    }

    public void setEstilistaSeleccionado(Integer estilistaSeleccionado) {
        this.estilistaSeleccionado = estilistaSeleccionado;
    }

    public Estilista getEstilistaActual() {
        return estilistaActual;
    }

    public List<Horario> getHorarios() {
        return horarios;
    }

    public String getTelefono() {
        if (administradorActual == null || administradorActual.getTelefono() == null || administradorActual.getTelefono().isBlank()) {
            return "No registrado";
        }
        return administradorActual.getTelefono();
    }

    public String getCorreo() {
        if (administradorActual == null || administradorActual.getCorreo() == null || administradorActual.getCorreo().isBlank()) {
            return "No registrado";
        }
        return administradorActual.getCorreo();
    }

    public String formatoHorario(Horario horario) {
        if (horario == null || horario.getHoraInicio() == null || horario.getHoraFin() == null) {
            return "No disponible";
        }
        DateTimeFormatter formato = DateTimeFormatter.ofPattern("h:mm a");
        return horario.getHoraInicio().format(formato) + " - " + horario.getHoraFin().format(formato);
    }

    public String getInicial() {
        if (estilistaActual == null || estilistaActual.getNombre() == null || estilistaActual.getNombre().isBlank()) {
            return "EM";
        }
        return estilistaActual.getNombre().substring(0, 1).toUpperCase();
    }
}
