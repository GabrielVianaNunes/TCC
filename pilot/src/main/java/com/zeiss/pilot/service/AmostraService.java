package com.zeiss.pilot.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import com.zeiss.pilot.util.ArmazenamentoArquivos;
import com.zeiss.pilot.dto.AmostraDTO;
import com.zeiss.pilot.entity.Amostra;
import com.zeiss.pilot.entity.Cliente;
import com.zeiss.pilot.entity.Usuario;
import com.zeiss.pilot.repository.AmostraRepository;
import com.zeiss.pilot.repository.ClienteRepository;
import com.zeiss.pilot.repository.UsuarioRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

@Service
public class AmostraService {

    @Value("${storage.pdf.base-path:C:/PDFs}")
    private String pastaBase;

    private static final Set<String> CARGOS_RECEBIDO_POR = Set.of("GESTOR", "TECNICO", "ESTAGIARIO");

    private final AmostraRepository repository;
    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;

    public AmostraService(AmostraRepository repository, UsuarioRepository usuarioRepository,
            ClienteRepository clienteRepository) {
        this.repository = repository;
        this.usuarioRepository = usuarioRepository;
        this.clienteRepository = clienteRepository;
    }

    public Page<AmostraDTO> listarPaginado(int page, int size, String query, String status) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "dataEntrada"));
        String q = (query  != null && !query.trim().isEmpty())  ? query.trim()  : null;
        String s = (status != null && !status.trim().isEmpty()) ? status.trim() : null;

        Page<Amostra> result = "Vencendo".equals(s)
                ? repository.searchVencendo(q, LocalDate.now(), pageable)
                : repository.search(q, s, pageable);

        return result.map(AmostraDTO::fromEntity);
    }

    public Map<String, Long> getKpis() {
        LocalDate hoje = LocalDate.now();
        return Map.of(
                "total",      repository.count(),
                "custodia",   repository.countByStatus("Em custódia"),
                "vencendo",   repository.countByStatusAndDataDevPrevistaLessThanEqual("Em custódia", hoje),
                "devolvidas", repository.countByStatus("Devolvida")
        );
    }

    public AmostraDTO buscarPorId(Long id) {
        Amostra a = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Amostra não encontrada: " + id));
        return AmostraDTO.fromEntity(a);
    }

    public AmostraDTO salvar(AmostraDTO dto) {
        Amostra entity = dto.toEntity();
        aplicarVinculos(entity, dto);
        return AmostraDTO.fromEntity(repository.save(entity));
    }

    public AmostraDTO atualizar(Long id, AmostraDTO dto) {
        Amostra atual = buscar(id);
        Amostra entity = dto.toEntity();
        entity.setId(id);
        // O anexo não vem do formulário: só muda pelo envio do arquivo.
        entity.setTermoAnexo(atual.getTermoAnexo());
        entity.setTermoAnexoNome(atual.getTermoAnexoNome());
        entity.setTermoAnexoObs(atual.getTermoAnexoObs());
        entity.setTermoAnexoData(atual.getTermoAnexoData());
        aplicarVinculos(entity, dto);
        return AmostraDTO.fromEntity(repository.save(entity));
    }

    private void aplicarVinculos(Amostra entity, AmostraDTO dto) {
        if (dto.getResponsavelId() == null) {
            throw new IllegalArgumentException("responsavelId é obrigatório.");
        }
        Usuario responsavel = usuarioRepository.findById(dto.getResponsavelId())
                .orElseThrow(() -> new RuntimeException("Usuário responsável não encontrado: " + dto.getResponsavelId()));
        if (responsavel.getCargo() == null || !CARGOS_RECEBIDO_POR.contains(responsavel.getCargo())) {
            throw new IllegalArgumentException("Usuário responsável deve ter cargo Gestor, Técnico ou Estagiário.");
        }

        if (dto.getClienteId() == null) {
            throw new IllegalArgumentException("clienteId é obrigatório.");
        }
        Cliente cliente = clienteRepository.findById(dto.getClienteId())
                .orElseThrow(() -> new RuntimeException("Cliente não encontrado: " + dto.getClienteId()));

        entity.setResponsavelUsuario(responsavel);
        entity.setResponsavel(responsavel.getNome());
        entity.setClienteEntidade(cliente);
        entity.setCliente(cliente.getNome());
    }

    public AmostraDTO anexarTermo(Long id, MultipartFile arquivo, String obs) throws IOException {
        Amostra amostra = buscar(id);
        String nome = ArmazenamentoArquivos.nomeSeguro(arquivo.getOriginalFilename());
        tipoDoTermo(nome);
        if (arquivo.isEmpty()) {
            throw new IllegalArgumentException("O arquivo está vazio.");
        }
        if (obs != null && obs.length() > 200) {
            throw new IllegalArgumentException("A observação deve ter no máximo 200 caracteres.");
        }
        // Um anexo anterior continua em disco: substituir não destrói o que já foi assinado.
        Path salvo = ArmazenamentoArquivos.salvar(arquivo, Paths.get(pastaBase, "Amostra" + id));
        amostra.setTermoAnexo(salvo.toString());
        amostra.setTermoAnexoNome(nome);
        amostra.setTermoAnexoObs(obs);
        amostra.setTermoAnexoData(LocalDate.now());
        return AmostraDTO.fromEntity(repository.save(amostra));
    }

    public ResponseEntity<Resource> abrirTermo(Long id) {
        Amostra amostra = buscar(id);
        if (amostra.getTermoAnexo() == null) {
            throw new RuntimeException("Termo não encontrado para a amostra: " + id);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(amostra.getTermoAnexoNome(), StandardCharsets.UTF_8).build().toString())
                .contentType(tipoDoTermo(amostra.getTermoAnexoNome()))
                .body(new FileSystemResource(amostra.getTermoAnexo()));
    }

    private static MediaType tipoDoTermo(String nome) {
        String extensao = nome.substring(nome.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return switch (extensao) {
            case "pdf" -> MediaType.APPLICATION_PDF;
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG;
            case "png" -> MediaType.IMAGE_PNG;
            default -> throw new IllegalArgumentException("Envie um arquivo PDF, JPG ou PNG.");
        };
    }

    private Amostra buscar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Amostra não encontrada: " + id));
    }

    public void deletar(Long id) {
        repository.deleteById(id);
    }
}
