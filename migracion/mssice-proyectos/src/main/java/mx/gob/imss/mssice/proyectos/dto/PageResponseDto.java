package mx.gob.imss.mssice.proyectos.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageResponseDto<T> {

    private List<T> content;
    private int pageNumber;
    private int pageSize;
    private long totalElements;
    private int totalPages;
    private boolean last;

    /** Envuelve una pagina de Spring Data mapeando cada renglon a su DTO. */
    public static <O, T> PageResponseDto<T> de(Page<O> pagina, Function<O, T> aDto) {
        return PageResponseDto.<T>builder()
                .content(pagina.getContent().stream().map(aDto).toList())
                .pageNumber(pagina.getNumber())
                .pageSize(pagina.getSize())
                .totalElements(pagina.getTotalElements())
                .totalPages(pagina.getTotalPages())
                .last(pagina.isLast())
                .build();
    }
}
