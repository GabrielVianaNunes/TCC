package com.zeiss.pilot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.zeiss.pilot.dto.EventoDTO;
import com.zeiss.pilot.dto.EventoRelatorioDTO;
import com.zeiss.pilot.entity.Evento;
import com.zeiss.pilot.entity.Usuario;
import com.zeiss.pilot.repository.EventoRepository;
import com.zeiss.pilot.repository.UsuarioRepository;

class EventoServiceTest {

    private final EventoRepository eventoRepository = mock(EventoRepository.class);
    private final UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
    private final EventoService service = new EventoService(eventoRepository, usuarioRepository);

    private static Evento evento(int convidados, int presentes) {
        Evento e = new Evento();
        e.setDataEvento(LocalDate.of(2026, 3, 10));
        e.setNumeroConvidados(convidados);
        e.setNumeroPresentes(presentes);
        return e;
    }

    @Test
    void adesaoMediaUsaPresentesSobreConvidadosEArredondaUmaCasa() {
        when(eventoRepository.findAll()).thenReturn(List.of(evento(3, 1), evento(3, 2)));

        // (33,33% + 66,67%) / 2 = 50,0 ; um único evento 1/3 = 33,3
        assertEquals(50.0, service.getRelatoriosEventos(null).getAdesaoMedia());
        when(eventoRepository.findAll()).thenReturn(List.of(evento(3, 1)));
        assertEquals(33.3, service.getRelatoriosEventos(null).getAdesaoMedia());
    }

    @Test
    void eventoSemConvidadosFicaForaDaMediaDeAdesao() {
        when(eventoRepository.findAll()).thenReturn(List.of(evento(0, 0), evento(10, 5)));

        assertEquals(50.0, service.getRelatoriosEventos(null).getAdesaoMedia());
    }

    @Test
    void adesaoMensalTrazMediaPorMesEOmiteMesSemConvidados() {
        Evento dezembro = evento(40, 37);
        dezembro.setDataEvento(LocalDate.of(2026, 12, 10));
        Evento semConvidados = evento(0, 0);
        semConvidados.setDataEvento(LocalDate.of(2026, 5, 2));
        when(eventoRepository.findAll())
                .thenReturn(List.of(evento(10, 5), evento(10, 10), dezembro, semConvidados));

        assertEquals(Map.of("MARCH", 75.0, "DECEMBER", 92.5), service.getRelatoriosEventos(null).getAdesaoMensal());
    }

    @Test
    void relatorioFiltraPorAnoEListaOsAnosDisponiveis() {
        Evento de2025 = evento(10, 2);
        de2025.setDataEvento(LocalDate.of(2025, 3, 5));
        when(eventoRepository.findAll()).thenReturn(List.of(de2025, evento(10, 8)));

        EventoRelatorioDTO relatorio = service.getRelatoriosEventos(2026);

        assertEquals(1, relatorio.getTotalEventos());
        assertEquals(80.0, relatorio.getAdesaoMedia());
        assertEquals(Map.of("MARCH", 80.0), relatorio.getAdesaoMensal());
        assertEquals(List.of(2026, 2025), relatorio.getAnos());
    }

    @Test
    void createEventoRejeitaMaisParticipantesQueConvidados() {
        EventoDTO dto = new EventoDTO();
        dto.setNumeroConvidados(5);
        dto.setNumeroParticipantes(6);

        assertThrows(IllegalArgumentException.class, () -> service.createEvento(dto));
        verify(eventoRepository, never()).save(any());
    }

    @Test
    void createEventoRejeitaValoresNegativos() {
        EventoDTO dto = new EventoDTO();
        dto.setNumeroConvidados(-1);

        assertThrows(IllegalArgumentException.class, () -> service.createEvento(dto));
    }

    @Test
    void updateEventoRejeitaMaisParticipantesQueConvidadosSemGravar() {
        when(eventoRepository.findById(1L)).thenReturn(Optional.of(evento(5, 3)));
        EventoDTO dto = new EventoDTO();
        dto.setNumeroConvidados(2);
        dto.setNumeroParticipantes(4);

        assertThrows(IllegalArgumentException.class, () -> service.updateEvento(1L, dto));
        verify(eventoRepository, never()).save(any());
    }

    @Test
    void createEventoPersisteConvidadosEParticipantes() {
        Usuario gestor = mock(Usuario.class);
        when(gestor.getCargo()).thenReturn("GESTOR");
        when(gestor.getNome()).thenReturn("Gestor");
        when(usuarioRepository.findById(9L)).thenReturn(Optional.of(gestor));
        when(eventoRepository.save(any(Evento.class))).thenAnswer(i -> i.getArgument(0));
        EventoDTO dto = new EventoDTO();
        dto.setResponsavelId(9L);
        dto.setNumeroConvidados(40);
        dto.setNumeroParticipantes(28);

        EventoDTO salvo = service.createEvento(dto);

        assertEquals(40, salvo.getNumeroConvidados());
        assertEquals(28, salvo.getNumeroParticipantes());
    }
}
