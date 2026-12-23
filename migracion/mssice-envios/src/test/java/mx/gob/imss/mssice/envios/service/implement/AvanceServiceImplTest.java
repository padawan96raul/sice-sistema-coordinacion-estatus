package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.envios.correo.Avance;
import mx.gob.imss.mssice.envios.correo.AvanceTest;
import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.formato.ErrorFormato;
import mx.gob.imss.mssice.envios.formato.FormatoEjecucion;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.helpers.AvanceMapper;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.projection.CasoCapturaProjection;
import mx.gob.imss.mssice.envios.projection.CatalogoProjection;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.TareaCapturaProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Reglas de la captura del avance sin base: el repositorio va simulado. */
class AvanceServiceImplTest {

    private final CorreoRepository repo = mock(CorreoRepository.class);
    private final ProyectoCorreoProjection proyecto = mock(ProyectoCorreoProjection.class);
    private final AvanceServiceImpl servicio = new AvanceServiceImpl(repo, new HelpersResponseService(), new AvanceMapper(), "America/Mexico_City");

    private static void sesion(String usuario, String rol) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(usuario).claim("roles", List.of(rol)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(rol))));
    }

    @BeforeEach
    void datos() {
        sesion("ana.demo", "ROLE_OPERATIVO");
        given(proyecto.getCveCuenta()).willReturn("ana.demo");
        given(proyecto.getRefAvance()).willReturn(AvanceTest.JSON);
        given(proyecto.getDesNota()).willReturn("Sin bloqueos.");
        given(repo.proyecto(3L)).willReturn(Optional.of(proyecto));
        given(repo.bloquearProyecto(3L)).willReturn(Optional.of(3L));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void consultaLoGuardadoConSuCalculo() {
        ResponseServiceDto r = servicio.consultar(3L);
        assertThat(r.getCode()).isEqualTo(200);
        AvanceDto d = (AvanceDto) r.getData();
        assertThat(d.indEditable()).isTrue();
        assertThat(d.indCapturado()).isTrue();
        assertThat(d.desNota()).isEqualTo("Sin bloqueos.");
        assertThat(d.ejecucion().filas()).hasSize(3);
        assertThat(d.calculo().totales().porEjecucion()).isEqualTo(81);
        assertThat(d.calculo().porTotalReportar()).isEqualByComparingTo("66.73");
        assertThat(d.calculo().actividades()).containsExactly(new BigDecimal("98.8"), new BigDecimal("27.5"), new BigDecimal("81"));
    }

    @Test
    void sinAvanceProponeLasActividadesDeSiempre() {
        given(proyecto.getRefAvance()).willReturn(null);
        AvanceDto d = (AvanceDto) servicio.consultar(3L).getData();
        assertThat(d.indCapturado()).isFalse();
        assertThat(d.resumen().actividades()).extracting(AvanceDto.Actividad::nomActividad)
                .containsExactlyElementsOf(Avance.ACTIVIDADES_DEFAULT.stream().map(Avance.Actividad::nombre).toList());
        assertThat(d.enlaces().indMostrar()).isFalse();
        assertThat(d.calculo().indResumenEnCorreo()).isFalse();
    }

    @Test
    void elJefeLeePeroNoEdita_yOtroOperativoRecibe404() {
        sesion("jefe.demo", "ROLE_JEFE");
        AvanceDto d = (AvanceDto) servicio.consultar(3L).getData();
        assertThat(d.indEditable()).isFalse();
        sesion("luis.demo", "ROLE_OPERATIVO");
        assertThat(servicio.consultar(3L).getCode()).isEqualTo(404);
        assertThat(servicio.guardar(3L, new AvanceDto(null, null, null, null, null, null, null, null)).getCode()).isEqualTo(404);
        verify(repo, never()).guardarAvance(anyLong(), anyString(), any(), anyBoolean(), anyString(), any());
    }

    @Test
    void guardaElJsonDeLa413YLaNota() {
        given(repo.guardarAvance(eq(3L), anyString(), any(), anyBoolean(), eq("ana.demo"), any())).willReturn(1);
        AvanceDto solicitud = new AvanceDto(" Sprint 5 ",
                new AvanceDto.Ejecucion(true, "cp", new BigDecimal("12"), List.of(
                        new AvanceDto.Fila("HU-01", new BigDecimal("4"), new BigDecimal("3"), BigDecimal.ONE, null, ""),
                        new AvanceDto.Fila("", null, null, null, null, null))),
                new AvanceDto.Resumen(true, "", List.of(new AvanceDto.Actividad("Ejecución", null, new BigDecimal("100"), "ejecucion"))),
                new AvanceDto.Enlaces(true, List.of(new AvanceDto.Enlace("Sprint:", "https://tfs.ejemplo.mx/s"), new AvanceDto.Enlace(" ", "")), null),
                "  Nota (demo)  ", null, null, null);
        ResponseServiceDto r = servicio.guardar(3L, solicitud);

        assertThat(r.getCode()).isEqualTo(200);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(repo).guardarAvance(eq(3L), json.capture(), eq("Nota (demo)"), eq(false), eq("ana.demo"), any());
        Avance guardado = Avance.leer(json.getValue());
        assertThat(guardado.titulo()).isEqualTo("Sprint 5");
        assertThat(guardado.ejecucion().filas()).hasSize(1);      // el renglón vacío no se guarda
        assertThat(guardado.ejecucion().identificados()).isEqualTo(12);
        assertThat(guardado.enlaces().lista()).hasSize(1);
        assertThat(json.getValue()).contains("\"modo_total\":\"cp\"").contains("\"diseno_auto_v48\":true");
        AvanceDto d = (AvanceDto) r.getData();
        assertThat(d.calculo().totales().porEjecucion()).isEqualTo(100);
        assertThat(d.calculo().totales().porDiseno()).isEqualByComparingTo("33.33");
    }

    @Test
    void laNotaVaciaSeGuardaComoNula() {
        given(repo.guardarAvance(eq(3L), anyString(), isNull(), anyBoolean(), eq("ana.demo"), any())).willReturn(1);
        assertThat(servicio.guardar(3L, new AvanceDto(null, null, null, null, "   ", null, null, null)).getCode()).isEqualTo(200);
    }

    @Test
    void unDatoInvalidoResponde400ConElRenglon() {
        AvanceDto mal = new AvanceDto(null, new AvanceDto.Ejecucion(true, null, null, List.of(
                new AvanceDto.Fila("HU-01", new BigDecimal("2.5"), null, null, null, null))), null, null, null, null, null, null);
        ResponseServiceDto r = servicio.guardar(3L, mal);
        assertThat(r.getCode()).isEqualTo(400);
        assertThat(r.getErrorCode()).isEqualTo("AVANCE_INVALIDO");
        assertThat(r.getBusinessMessage()).startsWith("Renglón 1 de la ejecución: el total de CP");
        verify(repo, never()).guardarAvance(anyLong(), anyString(), any(), anyBoolean(), anyString(), any());
    }

    // ---------------------------------------------------------------- formato de Excel

    private static MockMultipartFile csv(String contenido) {
        return new MockMultipartFile("archivo", "ejecucion.csv", "text/csv", contenido.getBytes(StandardCharsets.UTF_8));
    }

    private static final String CSV_VALIDO = "HU / CU / Módulo / Funcionalidad,Total CP,Exitosos,Fallidos,Pendientes\n"
            + "HU-01,10,6,2,\nHU-02,5,5,0,0\n";

    @Test
    void cargarReemplazaSoloLaTablaYConservaLoDemas() {
        given(repo.guardarSoloAvance(eq(3L), anyString(), eq("ana.demo"), any())).willReturn(1);
        ResponseServiceDto r = servicio.cargarFormato(3L, csv(CSV_VALIDO));

        assertThat(r.getCode()).isEqualTo(200);
        assertThat(r.getBusinessMessage()).isEqualTo("Se cargaron 2 fila(s) de la hoja «Resumen por HU». Total: 15 CP, 13 ejecutados. "
                + "La tabla de ejecución y los porcentajes ya se actualizaron.");
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(repo).guardarSoloAvance(eq(3L), json.capture(), eq("ana.demo"), any());
        verify(repo, never()).guardarAvance(anyLong(), anyString(), any(), anyBoolean(), anyString(), any()); // la nota no se toca
        Avance antes = Avance.leer(AvanceTest.JSON);
        Avance despues = Avance.leer(json.getValue());
        assertThat(despues.ejecucion().filas()).containsExactly(
                new Avance.Fila("HU-01", 10, 6, 2, null, ""), new Avance.Fila("HU-02", 5, 5, 0, 0, ""));
        assertThat(despues.ejecucion().mostrar()).isTrue();
        assertThat(despues.ejecucion().identificados()).isNull();
        assertThat(despues.ejecucion().modoTotal()).isEqualTo(antes.ejecucion().modoTotal());
        assertThat(despues.titulo()).isEqualTo(antes.titulo());
        assertThat(despues.resumen()).isEqualTo(antes.resumen());
        assertThat(despues.enlaces()).isEqualTo(antes.enlaces());
        AvanceDto d = (AvanceDto) r.getData();
        assertThat(d.desNota()).isEqualTo("Sin bloqueos.");
        assertThat(d.calculo().totales().porEjecucion()).isEqualTo(90); // modo «promedio»: (80 % + 100 %) / 2
    }

    @Test
    void sinActividadesPoneLasDeSiempreYAvisaElDisenoDelSgmp() {
        given(proyecto.getRefAvance()).willReturn(null);
        given(repo.guardarSoloAvance(eq(3L), anyString(), eq("ana.demo"), any())).willReturn(1);
        String sgmp = "Caso de prueba,Estatus,Observaciones\nCP001 Uno,Exitoso,HU1\nCP002 Dos,Fallido,HU1\nCP003-,,\n";
        ResponseServiceDto r = servicio.cargarFormato(3L, csv(sgmp));

        assertThat(r.getBusinessMessage()).isEqualTo("Se cargaron 2 casos de prueba del formato SGMP de Diseño y Ejecución (datos); "
                + "1 ID sin descripción ni estatus cuentan como identificados por diseñar. Total: 2 CP, 2 ejecutados. "
                + "Diseño: 2 de 3 CP identificados (66.67%). La tabla de ejecución y los porcentajes ya se actualizaron.");
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(repo).guardarSoloAvance(eq(3L), json.capture(), any(), any());
        Avance a = Avance.leer(json.getValue());
        assertThat(a.ejecucion().identificados()).isEqualTo(3);
        assertThat(a.resumen().actividades()).isEqualTo(Avance.ACTIVIDADES_DEFAULT);
    }

    @Test
    void unArchivoQueNoCumpleNoGuardaYDiceLosPrimeros12Errores() {
        StringBuilder mal = new StringBuilder("HU / CU / Módulo / Funcionalidad,Total CP,Exitosos,Fallidos\n");
        for (int i = 1; i <= 14; i++) mal.append("HU ").append(i).append(",0,0,0\n");
        ResponseServiceDto r = servicio.cargarFormato(3L, csv(mal.toString()));

        assertThat(r.getCode()).isEqualTo(400);
        assertThat(r.getErrorCode()).isEqualTo("FORMATO_INVALIDO");
        assertThat(r.getBusinessMessage())
                .startsWith("El archivo no cumple los criterios de aceptación. No se guardó nada. Corrige y vuelve a cargarlo:\n"
                        + "• «Resumen por HU» fila 2, Total CP: «0» debe ser un número entero mayor que 0.\n")
                .contains("fila 13, Total CP").doesNotContain("fila 14,").endsWith(".\n… y 2 más.");
        assertThat(servicio.cargarFormato(3L, null).getErrorCode()).isEqualTo("ARCHIVO_REQUERIDO");
        verify(repo, never()).guardarSoloAvance(anyLong(), anyString(), anyString(), any());
    }

    @Test
    void soloElDuenoCarga_yElJefeDescargaElFormato() throws Exception {
        sesion("jefe.demo", "ROLE_JEFE");
        assertThat(servicio.cargarFormato(3L, csv(CSV_VALIDO)).getCode()).isEqualTo(404);
        given(proyecto.getNomProyecto()).willReturn("Citas médicas (demo) / QA");
        ArchivoDescarga a = servicio.descargarFormato(3L);
        assertThat(a.error()).isNull();
        assertThat(a.nombre()).isEqualTo("Formato_ejecucion_CP_Citas_médicas_demo_QA.xlsx");
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(a.datos()))) {
            assertThat(libro.getSheetAt(1).getRow(3).getCell(0).getStringCellValue())
                    .isEqualTo(Avance.leer(AvanceTest.JSON).ejecucion().filas().get(0).nombre());
        }
        // HU-03 se capturó en pantalla con total 0 y 2 pendientes: sale en el formato y, como en la 4.13, al cargarlo de vuelta se
        // rechaza y el mensaje dice qué fila corregir.
        assertThatThrownBy(() -> FormatoEjecucion.leer(a.nombre(), a.datos())).isInstanceOf(ErrorFormato.class)
                .hasMessageStartingWith("«Resumen por HU» fila 6, Total CP: «0» debe ser un número entero mayor que 0.");
        sesion("luis.demo", "ROLE_OPERATIVO");
        assertThat(servicio.descargarFormato(3L).error().getCode()).isEqualTo(404);
        verify(repo, never()).guardarSoloAvance(anyLong(), anyString(), anyString(), any());
    }

    // ---- Actividades de la semana y casos manuales ----

    private static CatalogoProjection estado(String cve, String des) {
        CatalogoProjection c = mock(CatalogoProjection.class);
        given(c.getCve()).willReturn(cve);
        given(c.getDes()).willReturn(des);
        return c;
    }

    private static TareaCapturaProjection tareaGuardada(long id, String desc, String estado, String obs, boolean rec, String origen, Integer item) {
        TareaCapturaProjection t = mock(TareaCapturaProjection.class);
        given(t.getIdTarea()).willReturn(id);
        given(t.getDesTarea()).willReturn(desc);
        given(t.getCveEstado()).willReturn(estado);
        given(t.getDesObservacion()).willReturn(obs);
        given(t.getIndRecurrente()).willReturn(rec);
        given(t.getCveOrigen()).willReturn(origen);
        given(t.getNumItemTfs()).willReturn(item);
        return t;
    }

    private static CasoCapturaProjection casoGuardado(long id, String area, int ident, int dis, String origen) {
        CasoCapturaProjection c = mock(CasoCapturaProjection.class);
        given(c.getIdCaso()).willReturn(id);
        given(c.getNomArea()).willReturn(area);
        given(c.getNumIdentificados()).willReturn(ident);
        given(c.getNumDisenados()).willReturn(dis);
        given(c.getCveOrigen()).willReturn(origen);
        return c;
    }

    private void catalogo() {
        List<CatalogoProjection> estados = List.of(estado("concluido", "Concluido"), estado("en_proceso", "En proceso"),
                estado("pendiente", "Pendiente"));
        given(repo.estadosTarea()).willReturn(estados);
    }

    private static AvanceDto conActividades(List<AvanceDto.Tarea> tareas, List<AvanceDto.Caso> casos, Boolean limpiar) {
        return new AvanceDto(null, null, null, null, null, null, null, null, tareas, casos, limpiar, null, null);
    }

    @Test
    void consultaLasActividadesYCasos_conLosDeTfsYLasSugerenciasSinRepetir() {
        catalogo();
        given(proyecto.getIdProyecto()).willReturn(3L);
        given(proyecto.getIndLimpiarConcluidas()).willReturn(true);
        List<TareaCapturaProjection> tareas = List.of(tareaGuardada(7, "UX", "concluido", null, false, "manual", null),
                tareaGuardada(9, "Bug de login", "en_proceso", "#120 · Luis (demo)", false, "tfs", 120));
        given(repo.tareasCaptura(3L)).willReturn(tareas);
        List<CasoCapturaProjection> casos = List.of(casoGuardado(4, "Agendar cita", 12, 10, "manual"));
        given(repo.casosCaptura(3L)).willReturn(casos);
        given(repo.tareasCapturadas("ana.demo")).willReturn(List.of("UX", "Pruebas de humo"));

        AvanceDto d = (AvanceDto) servicio.consultar(3L).getData();
        assertThat(d.tareas()).extracting(AvanceDto.Tarea::desTarea, AvanceDto.Tarea::cveOrigen, AvanceDto.Tarea::numItemTfs)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("UX", "manual", null),
                        org.assertj.core.groups.Tuple.tuple("Bug de login", "tfs", 120));
        assertThat(d.tareas().get(0).desObservacion()).isEmpty();
        assertThat(d.casos()).singleElement().satisfies(c -> {
            assertThat(c.nomArea()).isEqualTo("Agendar cita");
            assertThat(c.numDisenados()).isEqualByComparingTo("10");
        });
        assertThat(d.indLimpiarConcluidas()).isTrue();
        assertThat(d.estadosTarea()).extracting(AvanceDto.EstadoTarea::desEstadoTarea).containsExactly("Concluido", "En proceso", "Pendiente");
        // Sin frases en sicet_frase: las de la 4.13 y luego lo que la persona ya escribió, sin repetir «UX».
        assertThat(d.sugerenciasTareas()).startsWith("Asistencia a Dailys toda la semana").endsWith("UX", "Pruebas de humo")
                .doesNotHaveDuplicates();
        assertThat(d.frases().observacion()).contains("Sin bloqueos");
        assertThat(d.frases().nota()).hasSize(2);

        sesion("jefe.demo", "ROLE_JEFE");
        AvanceDto j = (AvanceDto) servicio.consultar(3L).getData();
        assertThat(j.tareas()).hasSize(2);
        assertThat(j.sugerenciasTareas()).isNull();
        assertThat(j.frases()).isNull();
    }

    @Test
    void proyectoNuevo_proponeLasActividadesDeEjemplo_soloAlDueno() {
        given(proyecto.getIdProyecto()).willReturn(3L);
        given(proyecto.getRefAvance()).willReturn(null);
        AvanceDto d = (AvanceDto) servicio.consultar(3L).getData();
        assertThat(d.tareas()).isEqualTo(AvanceServiceImpl.TAREAS_EJEMPLO);
        assertThat(d.tareas().get(0).indRecurrente()).isTrue();
        assertThat(d.tareas().get(0).desObservacion()).isEqualTo("{dias_daily}\nHorario de {horario}");

        sesion("jefe.demo", "ROLE_JEFE");
        assertThat(((AvanceDto) servicio.consultar(3L).getData()).tareas()).isEmpty();
        sesion("ana.demo", "ROLE_OPERATIVO");
        given(proyecto.getRefAvance()).willReturn(AvanceTest.JSON); // ya capturó: no se proponen otra vez
        assertThat(((AvanceDto) servicio.consultar(3L).getData()).tareas()).isEmpty();
    }

    @Test
    void sinElIndicadorDeLimpiar_bloqueaElProyectoYConservaLoGuardado() {
        given(proyecto.getIndLimpiarConcluidas()).willReturn(true);
        given(repo.guardarAvance(eq(3L), anyString(), any(), anyBoolean(), eq("ana.demo"), any())).willReturn(1);
        ResponseServiceDto r = servicio.guardar(3L, new AvanceDto("", null, null, null, "", null, null, null));

        assertThat(r.getCode()).isEqualTo(200);
        var orden = inOrder(repo);
        orden.verify(repo).bloquearProyecto(3L);   // antes de leer lo actual: dos guardados esperan su turno
        orden.verify(repo).proyecto(3L);
        orden.verify(repo).guardarAvance(eq(3L), anyString(), isNull(), eq(true), eq("ana.demo"), any());
    }

    @Test
    void unProyectoQueNoSePuedeBloquear_responde404SinGuardar() {
        given(repo.bloquearProyecto(3L)).willReturn(Optional.empty());
        ResponseServiceDto r = servicio.guardar(3L, new AvanceDto("", null, null, null, "", null, null, null));
        assertThat(r.getCode()).isEqualTo(404);
        verify(repo, never()).guardarAvance(anyLong(), anyString(), any(), anyBoolean(), anyString(), any());
    }

    @Test
    void guardaLasManualesEnOrden_sinTocarLasDeTfs_yElIndicadorDeLimpiar() {
        catalogo();
        given(proyecto.getIdProyecto()).willReturn(3L);
        given(repo.guardarAvance(eq(3L), anyString(), any(), anyBoolean(), eq("ana.demo"), any())).willReturn(1);
        List<TareaCapturaProjection> tareas = List.of(tareaGuardada(7, "UX", "concluido", null, false, "manual", null));
        given(repo.tareasCaptura(3L)).willReturn(tareas);
        given(repo.insertarTarea(anyLong(), anyInt(), any(), anyString(), any(), anyBoolean(), anyString(), any())).willReturn(1);
        given(repo.insertarCaso(anyLong(), anyInt(), anyString(), anyInt(), anyInt(), anyString(), any())).willReturn(1);

        ResponseServiceDto r = servicio.guardar(3L, conActividades(List.of(
                new AvanceDto.Tarea(7L, "UX", "concluido", "", false, "manual", null),
                new AvanceDto.Tarea(9L, "Bug de login", "en_proceso", "", false, "tfs", 120),
                new AvanceDto.Tarea(null, "Pruebas de regresión", "En_Proceso", "Sin bloqueos", true, null, null)),
                List.of(new AvanceDto.Caso(null, "Agendar cita", new BigDecimal("12"), new BigDecimal("10"), null)), true));

        assertThat(r.getCode()).isEqualTo(200);
        verify(repo).guardarAvance(eq(3L), anyString(), isNull(), eq(true), eq("ana.demo"), any());
        var orden = inOrder(repo);
        orden.verify(repo).darDeBajaTareasManuales(eq(3L), any(), eq("ana.demo"));
        orden.verify(repo).insertarTarea(eq(3L), eq(0), eq("UX"), eq("concluido"), isNull(), eq(false), eq("ana.demo"), any());
        orden.verify(repo).insertarTarea(eq(3L), eq(1), eq("Pruebas de regresión"), eq("en_proceso"), eq("Sin bloqueos"), eq(true), eq("ana.demo"), any());
        verify(repo, never()).insertarTarea(anyLong(), anyInt(), eq("Bug de login"), anyString(), any(), anyBoolean(), anyString(), any());
        verify(repo).darDeBajaCasosManuales(eq(3L), any(), eq("ana.demo"));
        verify(repo).insertarCaso(eq(3L), eq(0), eq("Agendar cita"), eq(12), eq(10), eq("ana.demo"), any());
        assertThat(((AvanceDto) r.getData()).indLimpiarConcluidas()).isTrue();
    }

    @Test
    void guardarLoMismo_oSinListas_noReescribeNada() {
        catalogo();
        given(proyecto.getIdProyecto()).willReturn(3L);
        given(repo.guardarAvance(eq(3L), anyString(), any(), anyBoolean(), eq("ana.demo"), any())).willReturn(1);
        List<TareaCapturaProjection> tareas = List.of(tareaGuardada(7, "UX", "concluido", null, true, "manual", null),
                tareaGuardada(9, "Bug", "en_proceso", "", false, "tfs", 120));
        given(repo.tareasCaptura(3L)).willReturn(tareas);
        List<CasoCapturaProjection> casos = List.of(casoGuardado(4, "Agendar cita", 12, 10, "manual"));
        given(repo.casosCaptura(3L)).willReturn(casos);

        assertThat(servicio.guardar(3L, conActividades(List.of(new AvanceDto.Tarea(7L, " UX ", "concluido", null, true, "manual", null)),
                List.of(new AvanceDto.Caso(4L, "Agendar cita", new BigDecimal("12"), new BigDecimal("10"), "manual")), null)).getCode()).isEqualTo(200);
        assertThat(servicio.guardar(3L, new AvanceDto(null, null, null, null, null, null, null, null)).getCode()).isEqualTo(200);

        verify(repo, never()).darDeBajaTareasManuales(anyLong(), any(), anyString());
        verify(repo, never()).darDeBajaCasosManuales(anyLong(), any(), anyString());
        verify(repo, never()).insertarTarea(anyLong(), anyInt(), any(), anyString(), any(), anyBoolean(), anyString(), any());
    }

    @Test
    void unaActividadInvalida_noGuardaNada() {
        catalogo();
        ResponseServiceDto r = servicio.guardar(3L, conActividades(List.of(new AvanceDto.Tarea(null, "UX", "terminado", "", false, null, null)), null, null));
        assertThat(r.getCode()).isEqualTo(400);
        assertThat(r.getErrorCode()).isEqualTo("AVANCE_INVALIDO");
        assertThat(r.getBusinessMessage()).isEqualTo("Actividad de la semana 1: el estado «terminado» no existe.");
        verify(repo, never()).guardarAvance(anyLong(), anyString(), any(), anyBoolean(), anyString(), any());
        verify(repo, never()).darDeBajaTareasManuales(anyLong(), any(), anyString());
    }
}
