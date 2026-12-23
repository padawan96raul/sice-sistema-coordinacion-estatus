package mx.gob.imss.mssice.cuentas.repository;

import java.util.Optional;
import mx.gob.imss.mssice.cuentas.entity.CredencialEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CredencialRepository extends JpaRepository<CredencialEntity, Long> {

    Optional<CredencialEntity> findByIdCuenta(Long idCuenta);
}
