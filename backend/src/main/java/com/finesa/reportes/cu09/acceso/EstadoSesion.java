package com.finesa.reportes.cu09.acceso;

record EstadoSesion(String modo, String usuario, String csrfToken, String csrfHeader, boolean inventarioJdbc,
                    boolean puedeConsultar, boolean puedeExportar) {
}
