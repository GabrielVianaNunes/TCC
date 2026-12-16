package com.zeiss.pilot.service;

import com.zeiss.pilot.entity.Usuario;
import com.zeiss.pilot.repository.UsuarioRepository;
import java.text.Collator;
import java.util.Locale;

import com.zeiss.pilot.dto.VerificacaoAmbientalDTO;
import com.zeiss.pilot.entity.VerificacaoAmbiental;
import com.zeiss.pilot.repository.VerificacaoAmbientalRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class VerificacaoAmbientalService {

    private final VerificacaoAmbientalRepository repository;

    private final UsuarioRepository usuarioRepository;

    public VerificacaoAmbientalService(VerificacaoAmbientalRepository repository,
                                       UsuarioRepository usuarioRepository) {
        this.repository = repository;
        this.usuarioRepository = usuarioRepository;
    }

    public List<VerificacaoAmbientalDTO> listar() {
        return repository.findAll().stream()
                .map(VerificacaoAmbientalDTO::fromEntity)
                .collect(Collectors.toList());
    }

    /** Nomes dos usuários cadastrados, de qualquer perfil, para o campo de responsável. */
    public List<String> listarResponsaveis() {
        return usuarioRepository.findAll().stream()
                .map(Usuario::getNome)
                .filter(nome -> nome != null && !nome.isBlank())
                .distinct()
                .sorted(Collator.getInstance(Locale.forLanguageTag("pt-BR")))
                .collect(Collectors.toList());
    }

    /** Registro feito pela tela: o responsável precisa ser um usuário cadastrado. */
    public VerificacaoAmbientalDTO registrar(VerificacaoAmbientalDTO dto) {
        if (dto.getResponsavel() == null || !usuarioRepository.existsByNome(dto.getResponsavel())) {
            throw new IllegalArgumentException("Selecione um responsável cadastrado no sistema.");
        }
        return salvar(dto);
    }

    public VerificacaoAmbientalDTO salvar(VerificacaoAmbientalDTO dto) {
        VerificacaoAmbiental saved = repository.save(dto.toEntity());
        return VerificacaoAmbientalDTO.fromEntity(saved);
    }
}
