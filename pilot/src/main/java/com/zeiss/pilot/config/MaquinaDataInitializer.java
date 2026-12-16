package com.zeiss.pilot.config;

import com.zeiss.pilot.entity.Maquina;
import com.zeiss.pilot.repository.MaquinaRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MaquinaDataInitializer {

    private final MaquinaRepository maquinaRepository;

    public MaquinaDataInitializer(MaquinaRepository maquinaRepository) {
        this.maquinaRepository = maquinaRepository;
    }

    @PostConstruct
    public void initMachines() {
        // CMM primeiro: o DataSeeder conta com os ids 1 a 4 num banco novo
        if (maquinaRepository.countByCategoria(Maquina.CMM) == 0) initCmm();
        if (maquinaRepository.countByCategoria(Maquina.SCANNER) == 0) initScanners();
    }

    private void initCmm() {

        maquinaRepository.save(build(
            "Zeiss Duramax HTG", "Duramax HTG", "Medição por Coordenadas (CMM)",
            "700 x 700 x 600 mm", "Carl Zeiss", 2019, "CMM-001", "Ativa"
        ));
        maquinaRepository.save(build(
            "Zeiss O-Inspect 863", "O-Inspect", "Multi-sensor Óptico",
            "300 x 200 x 200 mm", "Carl Zeiss", 2021, "CMM-002", "Ativa"
        ));
        maquinaRepository.save(build(
            "Zeiss Bosello MAX", "Bosello MAX", "Tomografia Computadorizada (CT)",
            "Ø 520 x 1.200 mm", "Carl Zeiss", 2022, "CT-001", "Ativa"
        ));
        maquinaRepository.save(build(
            "Zeiss Prismo Standard", "Prismo Standard", "Medição por Coordenadas (CMM)",
            "700 x 1.000 x 600 mm", "Carl Zeiss", 2020, "CMM-003", "Manutenção"
        ));

        System.out.println("[INIT] 4 máquinas cadastradas.");
    }

    private void initScanners() {
        maquinaRepository.save(scanner("T-SCAN Hawk 2", "TSH2-2024-001"));
        maquinaRepository.save(scanner("ATOS Q", "ATOSQ-2023-001"));
        System.out.println("[INIT] 2 scanners cadastrados.");
    }

    private Maquina scanner(String nome, String numeroSerie) {
        Maquina m = new Maquina();
        m.setNome(nome);
        m.setFabricante("Carl Zeiss");
        m.setPatrimonioId(numeroSerie);
        m.setStatus("Ativa");
        m.setCategoria(Maquina.SCANNER);
        return m;
    }

    private Maquina build(String nome, String modelo, String tipoMedida,
                          String volume, String fabricante, int ano,
                          String patrimonio, String status) {
        Maquina m = new Maquina();
        m.setNome(nome);
        m.setModelo(modelo);
        m.setTipoMedida(tipoMedida);
        m.setVolumeMedicao(volume);
        m.setFabricante(fabricante);
        m.setAnoInstalacao(ano);
        m.setPatrimonioId(patrimonio);
        m.setStatus(status);
        m.setLigada(false);
        return m;
    }
}
