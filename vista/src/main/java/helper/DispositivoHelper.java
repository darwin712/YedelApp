package helper;

import jakarta.faces.context.FacesContext;

public class DispositivoHelper {

    public static boolean esMovil() {
        FacesContext contexto = FacesContext.getCurrentInstance();
        if (contexto == null) {
            return false;
        }
        String agente = contexto.getExternalContext().getRequestHeaderMap().get("User-Agent");
        return agente != null && agente.contains("Mobi");
    }
}