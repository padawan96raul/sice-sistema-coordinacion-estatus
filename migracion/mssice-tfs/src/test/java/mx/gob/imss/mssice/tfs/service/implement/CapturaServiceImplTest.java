package mx.gob.imss.mssice.tfs.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.tfs.captura.AlmacenNfs;
import mx.gob.imss.mssice.tfs.config.NfsPropiedades;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.projection.ProyectoTfsProjection;
import mx.gob.imss.mssice.tfs.repository.CapturaRepository;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class CapturaServiceImplTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T18:00:00Z");
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 0};

    @TempDir Path nfs;
    private final CapturaRepository repo = mock(CapturaRepository.class);
    private final ProyectoTfsRepository proyectos = mock(ProyectoTfsRepository.class);
    private final ProyectoTfsProjection proyecto = mock(ProyectoTfsProjection.class);
    private CapturaServiceImpl servicio;

    @BeforeEach
    void preparar() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("ana.demo").claim("roles", List.of("ROLE_OPERATIVO")).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_OPERATIVO"))));
        given(proyecto.getCveCuenta()).willReturn("ana.demo");
        given(proyectos.consultar(3L)).willReturn(Optional.of(proyecto));
        given(repo.insertar(anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(), anyString(), anyString(), any()))
                .willReturn(Optional.of(11L));
        servicio = new CapturaServiceImpl(repo, proyectos, new AlmacenNfs(new NfsPropiedades(nfs.toString(), "ds")), new HelpersResponseService(),
                Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void subeLaImagenAlNfsConSuHuella() throws Exception {
        ResponseServiceDto r = servicio.subirImagen(3L, new MockMultipartFile("archivo", "consulta.png", "image/png", PNG));
        assertThat(r.getCode()).isEqualTo(200);
        ArgumentCaptor<String> ruta = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> sha = ArgumentCaptor.forClass(String.class);
        verify(repo).insertar(eq(3L), eq("imagen_tfs"), eq("consulta.png"), ruta.capture(), eq("image/png"), eq((long) PNG.length), sha.capture(),
                eq("ana.demo"), eq(AHORA));
        assertThat(ruta.getValue()).matches("SICE/DS/imagen_tfs/3/[0-9a-f-]{36}\\.png");
        assertThat(Files.readAllBytes(nfs.resolve(ruta.getValue()))).isEqualTo(PNG);
        assertThat(sha.getValue()).isEqualTo(CapturaServiceImpl.sha256(PNG)).hasSize(64);
        verify(proyectos).bloquearProyecto(3L);
    }

    @Test
    void rechazaLoQueNoEsImagenYNoEscribeNada() throws Exception {
        ResponseServiceDto r = servicio.subirImagen(3L, new MockMultipartFile("archivo", "x.png", "image/png", "no soy png".getBytes()));
        assertThat(r.getCode()).isEqualTo(400);
        assertThat(r.getErrorCode()).isEqualTo("CAPTURA_INVALIDA");
        verify(repo, never()).insertar(anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(), anyString(), anyString(), any());
        try (var s = Files.list(nfs)) {
            assertThat(s).isEmpty();
        }
        assertThat(servicio.subirImagen(3L, null).getErrorCode()).isEqualTo("ARCHIVO_REQUERIDO");
    }

    @Test
    void unProyectoAjenoResponde404() {
        given(proyecto.getCveCuenta()).willReturn("luis.demo");
        assertThat(servicio.subirImagen(3L, new MockMultipartFile("archivo", "c.png", "image/png", PNG)).getCode()).isEqualTo(404);
        assertThat(servicio.consultar(3L).getCode()).isEqualTo(404);
    }

    @Test
    void agregaDashboardsHastaCincoYConLigaHttp() throws Exception {
        given(repo.dashboards(3L)).willReturn(Optional.of("[]"));
        MockMultipartFile f = new MockMultipartFile("archivo", "d.png", "image/png", PNG);
        assertThat(servicio.agregarDashboard(3L, "Avance (demo)", "https://tfs.ejemplo.mx/d", f).getCode()).isEqualTo(200);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(repo).guardarDashboards(eq(3L), json.capture(), eq("ana.demo"), eq(AHORA));
        assertThat(json.getValue()).isEqualTo("[{\"titulo\":\"Avance (demo)\",\"url\":\"https://tfs.ejemplo.mx/d\",\"id_archivo\":11}]");

        assertThat(servicio.agregarDashboard(3L, "X", "javascript:alert(1)", f).getErrorCode()).isEqualTo("CAPTURA_INVALIDA");
        assertThat(servicio.agregarDashboard(3L, " ", "", f).getBusinessMessage()).contains("título");
        given(repo.dashboards(3L)).willReturn(Optional.of("[{},{},{},{},{}]"));
        assertThat(servicio.agregarDashboard(3L, "Sexto", "", f).getBusinessMessage()).contains("hasta 5");
    }

    @Test
    void quitaUnDashboardDeLaListaYDaDeBajaSuArchivo() {
        given(repo.dashboards(3L)).willReturn(Optional.of("[{\"titulo\":\"A\",\"url\":\"\",\"id_archivo\":11},{\"titulo\":\"B\",\"url\":\"\",\"id_archivo\":12}]"));
        assertThat(servicio.quitarDashboard(3L, 11L).getCode()).isEqualTo(200);
        verify(repo).darDeBaja(3L, 11L, "ana.demo", AHORA);
        verify(repo).guardarDashboards(3L, "[{\"titulo\":\"B\",\"url\":\"\",\"id_archivo\":12}]", "ana.demo", AHORA);
        assertThat(servicio.quitarDashboard(3L, 99L).getCode()).isEqualTo(404);
    }

    @Test
    void elAlmacenNoSaleDeSuCarpeta() {
        AlmacenNfs a = new AlmacenNfs(new NfsPropiedades(nfs.toString(), "DS"));
        assertThatThrownBy(() -> a.leer("../etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a.leer("/etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AlmacenNfs(new NfsPropiedades(nfs.toString(), "../x"))).isInstanceOf(IllegalStateException.class);
    }
}
