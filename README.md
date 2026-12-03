# Gestión de Reportes · FINESA

## Piloto CU-09

El Inventario de Pagarés COMFANDI consulta el conjunto sintético de la Etapa 1. El listado aplica crédito exacto, producto exacto y fechas de desembolso inclusivas. «Descargar Excel» incluye todas las filas de la consulta aplicada. Si la consulta está vacía, descarga un archivo con los encabezados.

### Ejecución local

Requisitos: JDK 21, Maven 3.9, Node.js 24 y pnpm 11.25.

En una terminal, desde la raíz del repositorio:

```powershell
cd backend
mvn spring-boot:run
```

En otra terminal, desde la raíz:

```powershell
cd frontend
pnpm install --frozen-lockfile
pnpm start
```

Abre [el piloto local](http://127.0.0.1:4200). El frontend redirige `/api` al backend local en el puerto `8080`. El backend escucha en loopback y contiene solo el conjunto sintético. Las validaciones de JDBC e identidad corporativa corresponden al incremento integrado.

### Verificación

- Ejecuta `mvn test` desde `backend`. Las pruebas comparan la API y el Excel exportado con `CU-09_Excel_esperado.xlsx`, incluidos los tipos de celdas y los ceros iniciales.
- Ejecuta `pnpm build` desde `frontend` para compilar Angular.
- El conjunto de datos y el resultado de referencia están en [Etapa 1 · CU-09](documentacion/etapa-01/cu-09/).
- El perfil opcional y la comprobación de metadatos de IBM i se describen en [JDBC de CU-09 en pruebas](documentacion/etapa-01/cu-09/13_CU-09_JDBC_en_pruebas.txt).
- La pantalla de acceso y el perfil corporativo se describen en [Acceso CU-09 con MicroAD](documentacion/etapa-01/cu-09/14_CU-09_Acceso_MicroAD.txt).
