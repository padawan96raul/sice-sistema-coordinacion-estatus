package mx.gob.imss.mssice.cuentas.repository;

import java.util.Optional;
import mx.gob.imss.mssice.cuentas.entity.ConexionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ConexionRepository extends JpaRepository<ConexionEntity, Long> {
    Optional<ConexionEntity> findByIdCuenta(Long idCuenta);
}
