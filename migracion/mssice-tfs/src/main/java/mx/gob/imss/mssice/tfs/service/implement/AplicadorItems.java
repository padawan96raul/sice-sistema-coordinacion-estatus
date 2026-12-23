package mx.gob.imss.mssice.tfs.service.implement;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.tfs.dto.ResultadoCargaDto;
import mx.gob.imss.mssice.tfs.entity.AvanceCasoAreaEntity;
import mx.gob.imss.mssice.tfs.entity.ItemTfsEntity;
import mx.gob.imss.mssice.tfs.entity.TareaEntity;
import mx.gob.imss.mssice.tfs.helpers.ReglasTfs;
import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;
import mx.gob.imss.mssice.tfs.projection.ProyectoTfsProjection;
import mx.gob.imss.mssice.tfs.repository.AvanceCasoAreaRepository;
import mx.gob.imss.mssice.tfs.repository.ItemTfsRepository;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import mx.gob.imss.mssice.tfs.repository.TareaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Guarda lo leído en una sola transacción (aplicar_items de la 4.13): reemplaza los elementos del tipo y,
 * según el tipo, las tareas de origen TFS o el conteo de casos por área. Va en su propio bean para que la
 * llamada a TFS (lenta, externa) quede fuera de la transacción.
 */
@Component
@RequiredArgsConstructor
public class AplicadorItems {

    private static final int ORDEN_INICIAL = 1000; // como la 4.13: después de las tareas y casos manuales
    private static final int MAX_OMITIDOS_LISTADOS = 10;

    private final ProyectoTfsRepository proyectoRepository;
    private final ItemTfsRepository itemRepository;
    private final TareaRepository tareaRepository;
    private final AvanceCasoAreaRepository casoRepository;

    @Transactional
    public ResultadoCargaDto aplicar(ProyectoTfsProjection p, String tipo, List<ElementoTfs> leidos, String usuario) {
        Long id = p.getIdProyecto();
        // Primero el candado del proyecto: otra carga del mismo proyecto (botón, programador o importación) espera aquí.
        proyectoRepository.bloquearProyecto(id);
        Instant ahora = Instant.now();
        Integer idTipo = proyectoRepository.idTipoItem(tipo).orElseThrow(() -> new IllegalStateException("Falta el tipo " + tipo + " en sicec_tipo_item_tfs"));

        // Un ID por elemento: sin ID numérico o repetido no se puede guardar (num_item_tfs NOT NULL, índice único).
        Map<Integer, ElementoTfs> unicos = new LinkedHashMap<>();
        List<String> omitidos = new ArrayList<>();
        for (ElementoTfs e : leidos) {
            if (e.numItem() == null || unicos.containsKey(e.numItem())) omitidos.add(e.ref() == null || e.ref().isEmpty() ? "(sin ID)" : e.ref());
            else unicos.put(e.numItem(), e);
        }
        List<ElementoTfs> items = new ArrayList<>(unicos.values());

        itemRepository.darDeBajaPorTipo(id, idTipo, ahora, usuario);
        itemRepository.flush();
        itemRepository.saveAll(items.stream().map(e -> entidad(id, idTipo, e, ahora, usuario)).toList());

        ResultadoCargaDto.ResultadoCargaDtoBuilder r = ResultadoCargaDto.builder()
                .cveTipoItemTfs(tipo).numCargados(items.size()).numOmitidos(omitidos.size())
                .refOmitidos(omitidos.isEmpty() ? null : omitidos.subList(0, Math.min(omitidos.size(), MAX_OMITIDOS_LISTADOS)));
        if ("tarea".equals(tipo)) r.numTareas(tareas(id, items, ahora, usuario));
        if ("caso".equals(tipo)) r.numGruposCasos(casos(p, leidosConTitulo(leidos), ahora, usuario));
        proyectoRepository.registrarSincronizacion(id, ahora, null);
        return r.build();
    }

    /** El error de la última sincronización se guarda aunque la carga falle: va en su propia transacción. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarError(Long idProyecto, String error) {
        proyectoRepository.registrarSincronizacion(idProyecto, Instant.now(), ReglasTfs.recortar(error, 2000));
    }

    /** Candado del programador, en su propia transacción para que los demás pods lo vean antes de llamar a TFS. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean tomarSincronizacion(Long idProyecto, Instant ahora, Instant limite) {
        return proyectoRepository.tomarSincronizacion(idProyecto, ahora, limite) == 1;
    }

    private int tareas(Long id, List<ElementoTfs> items, Instant ahora, String usuario) {
        Integer origen = idOrigenTfs();
        tareaRepository.darDeBajaPorOrigen(id, origen, ahora, usuario);
        List<TareaEntity> nuevas = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            ElementoTfs it = items.get(i);
            String obs = ("#" + it.numItem() + (it.asignado().isEmpty() ? "" : " · " + it.asignado()));
            TareaEntity t = new TareaEntity();
            t.setIdProyecto(id);
            t.setNumOrden(ORDEN_INICIAL + i);
            t.setDesTarea(ReglasTfs.recortar(it.titulo(), 1000));
            t.setIdEstadoTarea(proyectoRepository.idEstadoTarea(ReglasTfs.estadoTarea(it.estado()))
                    .orElseThrow(() -> new IllegalStateException("Falta un estado en sicec_estado_tarea")));
            t.setDesObservacion(ReglasTfs.recortar(obs, 2000));
            t.setIdOrigenRegistro(origen);
            t.setNumItemTfs(it.numItem());
            t.setIndRecurrente(false);
            t.setCveUsuarioAlta(usuario);
            t.setStpAlta(ahora);
            nuevas.add(t);
        }
        tareaRepository.saveAll(nuevas);
        return nuevas.size();
    }

    /** Los casos se cuentan con todos los renglones leídos, tengan ID o no: el conteo no necesita el ID. */
    private int casos(ProyectoTfsProjection p, List<ElementoTfs> leidos, Instant ahora, String usuario) {
        List<String> propios = proyectoRepository.estadosDisenado(p.getIdProyecto());
        Set<String> disenado = propios.isEmpty()
                ? ReglasTfs.conjunto(proyectoRepository.estadosDisenadoDefault().orElse(""))
                : Set.copyOf(propios);
        String modo = p.getCveAgrupacionCaso() == null ? "area" : p.getCveAgrupacionCaso();
        Map<String, int[]> grupos = new LinkedHashMap<>();
        leidos.stream().sorted(Comparator.comparing(it -> ReglasTfs.grupoCaso(it, modo))).forEach(it -> {
            int[] g = grupos.computeIfAbsent(ReglasTfs.grupoCaso(it, modo), k -> new int[2]);
            g[0]++;
            if (disenado.contains((it.estado() == null ? "" : it.estado()).strip().toLowerCase())) g[1]++;
        });
        Integer origen = idOrigenTfs();
        casoRepository.darDeBajaPorOrigen(p.getIdProyecto(), origen, ahora, usuario);
        List<AvanceCasoAreaEntity> nuevos = new ArrayList<>();
        int i = 0;
        for (Map.Entry<String, int[]> g : grupos.entrySet()) {
            AvanceCasoAreaEntity c = new AvanceCasoAreaEntity();
            c.setIdProyecto(p.getIdProyecto());
            c.setNumOrden(ORDEN_INICIAL + i++);
            c.setNomArea(ReglasTfs.recortar(g.getKey(), 300));
            c.setNumIdentificados(g.getValue()[0]);
            c.setNumDisenados(g.getValue()[1]);
            c.setIdOrigenRegistro(origen);
            c.setCveUsuarioAlta(usuario);
            c.setStpAlta(ahora);
            nuevos.add(c);
        }
        casoRepository.saveAll(nuevos);
        return nuevos.size();
    }

    private static List<ElementoTfs> leidosConTitulo(List<ElementoTfs> leidos) {
        return leidos.stream().filter(e -> e.titulo() != null && !e.titulo().isBlank()).toList();
    }

    private Integer idOrigenTfs() {
        return proyectoRepository.idOrigen("tfs").orElseThrow(() -> new IllegalStateException("Falta el origen tfs en sicec_origen_registro"));
    }

    private static ItemTfsEntity entidad(Long idProyecto, Integer idTipo, ElementoTfs e, Instant ahora, String usuario) {
        ItemTfsEntity i = new ItemTfsEntity();
        i.setIdProyecto(idProyecto);
        i.setIdTipoItemTfs(idTipo);
        i.setNumItemTfs(e.numItem());
        i.setDesTitulo(ReglasTfs.recortar(e.titulo(), 500));
        i.setTipWorkItemTfs(ReglasTfs.recortar(e.tipoWorkItem(), 100));
        i.setNomEstadoTfs(ReglasTfs.recortar(e.estado(), 100));
        i.setNomAsignado(ReglasTfs.recortar(e.asignado(), 150));
        i.setNomSeveridad(ReglasTfs.recortar(e.severidad(), 60));
        i.setNomPrioridad(ReglasTfs.recortar(e.prioridad(), 30));
        i.setNomArea(ReglasTfs.recortar(e.area(), 300));
        i.setDesEtiquetas(ReglasTfs.recortar(e.etiquetas(), 1000));
        i.setNomIteracion(ReglasTfs.recortar(e.iteracion(), 300));
        i.setStpCreadoTfs(e.creado());
        i.setStpModificadoTfs(e.modificado());
        i.setRefUrl(ReglasTfs.recortar(e.url(), 1000));
        i.setCveUsuarioAlta(usuario);
        i.setStpAlta(ahora);
        return i;
    }
}
