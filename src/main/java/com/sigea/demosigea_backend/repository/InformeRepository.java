package com.sigea.demosigea_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

/**
 * Ejecuta las consultas de solo lectura de los informes parametrizables (HU-30). El SQL y los parámetros los arma
 * {@link ConsultasInformes#construir}; aquí solo se ejecutan.
 *
 * @author SIGEA Development Team
 * @version 1.0
 * @since 2026
 */
@Repository
public class InformeRepository {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Ejecuta la consulta.
     *
     * @param consulta SQL nativo y parámetros.
     * @return filas, cada una con un valor por columna del informe.
     */
    public List<Object[]> consultar(ConsultasInformes.Consulta consulta) {
        Query query = entityManager.createNativeQuery(consulta.sql());
        consulta.parametros().forEach(query::setParameter);
        List<?> resultado = query.getResultList();
        List<Object[]> filas = new ArrayList<>(resultado.size());
        for (Object fila : resultado) {
            filas.add(fila instanceof Object[] valores ? valores : new Object[]{fila});
        }
        return filas;
    }
}
