package com.zeiss.pilot.dto;

import java.util.List;
import java.util.Map;

public class EventoRelatorioDTO {
    private long totalEventos;
    private double adesaoMedia;
    private Map<String, Long> distribuicaoMensal; // Mês -> Quantidade de eventos
    private Map<String, Double> adesaoMensal; // Mês -> Presença média (%); só meses com convidados
    private List<Integer> anos; // Anos que têm evento, do mais recente para o mais antigo

    // Construtor padrão
    public EventoRelatorioDTO() {}

    public EventoRelatorioDTO(long totalEventos, double adesaoMedia, Map<String, Long> distribuicaoMensal,
                              Map<String, Double> adesaoMensal,
                              List<Integer> anos) {
        this.totalEventos = totalEventos;
        this.adesaoMedia = adesaoMedia;
        this.distribuicaoMensal = distribuicaoMensal;
        this.adesaoMensal = adesaoMensal;
        this.anos = anos;
    }

    public long getTotalEventos() {
        return totalEventos;
    }

    public void setTotalEventos(long totalEventos) {
        this.totalEventos = totalEventos;
    }

    public double getAdesaoMedia() {
        return adesaoMedia;
    }

    public void setAdesaoMedia(double adesaoMedia) {
        this.adesaoMedia = adesaoMedia;
    }

    public Map<String, Long> getDistribuicaoMensal() {
        return distribuicaoMensal;
    }

    public void setDistribuicaoMensal(Map<String, Long> distribuicaoMensal) {
        this.distribuicaoMensal = distribuicaoMensal;
    }

    public Map<String, Double> getAdesaoMensal() {
        return adesaoMensal;
    }

    public void setAdesaoMensal(Map<String, Double> adesaoMensal) {
        this.adesaoMensal = adesaoMensal;
    }

    public List<Integer> getAnos() {
        return anos;
    }

    public void setAnos(List<Integer> anos) {
        this.anos = anos;
    }
}
