package com.zeiss.pilot.repository;

import com.zeiss.pilot.entity.Maquina;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaquinaRepository extends JpaRepository<Maquina, Long> {
    long countByCategoria(String categoria);
    List<Maquina> findByCategoriaOrderById(String categoria);
}
