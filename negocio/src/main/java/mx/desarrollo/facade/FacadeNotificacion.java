package mx.desarrollo.facade;

import mx.desarrollo.delegate.DelegateNotificacion;
import mx.desarrollo.entity.Notificacion;
import java.util.List;

public class FacadeNotificacion {
    private final DelegateNotificacion delegate = new DelegateNotificacion();

    public void notificarCliente(Integer idCliente, String categoria, String titulo, String mensaje) {
        delegate.notificarCliente(idCliente, categoria, titulo, mensaje);
    }
    public void notificarAdminsDeEstilista(Integer idEstilista, String categoria, String titulo, String mensaje) {
        delegate.notificarAdminsDeEstilista(idEstilista, categoria, titulo, mensaje);
    }

    public void reemplazarStock(Integer idAdmin, String texto) {
        delegate.reemplazarStock(idAdmin, texto);
    }
    public List<Notificacion> listar(String tipo, Integer id, int limite) {
        return delegate.listar(tipo, id, limite);
    }
    public long contarNoLeidas(String tipo, Integer id) {
        return delegate.contarNoLeidas(tipo, id);
    }
    public void marcarLeida(Integer idNotificacion, String tipo, Integer id) {
        delegate.marcarLeida(idNotificacion, tipo, id);
    }
    public void marcarTodasLeidas(String tipo, Integer id) {
        delegate.marcarTodasLeidas(tipo, id);
    }
}