package com.zeiss.pilot.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.zeiss.pilot.util.ArmazenamentoArquivos;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.ContentDisposition;
import com.zeiss.pilot.dto.DocumentoPDFDTO;
import com.zeiss.pilot.entity.DocumentoPDF;
import com.zeiss.pilot.entity.Usuario;
import com.zeiss.pilot.repository.DocumentoPDFRepository;

@Service
public class DocumentoPDFService {

    private final DocumentoPDFRepository documentoRepository;

    // Configurável via storage.pdf.base-path (env STORAGE_PDF_PATH) — o
    // padrão C:/PDFs vale para o ambiente de desenvolvimento local; em
    // Docker/produção o docker-compose.yml aponta para um caminho Linux
    // com volume nomeado, para o arquivo sobreviver a um redeploy.
    @Value("${storage.pdf.base-path:C:/PDFs}")
    private String pastaBase;

    private static final Map<String, MediaType> TIPOS_PERMITIDOS = Map.of(
            "pdf", MediaType.APPLICATION_PDF,
            "jpg", MediaType.IMAGE_JPEG,
            "jpeg", MediaType.IMAGE_JPEG,
            "png", MediaType.IMAGE_PNG);

    public DocumentoPDFService(DocumentoPDFRepository documentoRepository) {
        this.documentoRepository = documentoRepository;
    }

    @Transactional
    public DocumentoPDFDTO salvarArquivo(MultipartFile file,
                                         LocalDate dataExpiracao,
                                         Usuario usuario) throws IOException {
        DocumentoPDFDTO dados = new DocumentoPDFDTO();
        dados.setDataExpiracao(dataExpiracao);
        return salvarDocumento(file, dados, usuario);
    }

    /** @param dados tipo, nome, datas e observações; todos opcionais */
    @Transactional
    public DocumentoPDFDTO salvarDocumento(MultipartFile file, DocumentoPDFDTO dados,
                                           Usuario usuario) throws IOException {
        String extensao = extensaoPermitida(file.getOriginalFilename());

        // --- armazenamento físico ---
        Long usuarioId = usuario.getId();
        String nomeArquivo = nomeDeExibicao(dados.getNomeArquivo(), file.getOriginalFilename(), extensao);
        String caminhoFinal = ArmazenamentoArquivos.salvar(file, Paths.get(pastaBase, "Usuario" + usuarioId)).toString();

        DocumentoPDF doc = new DocumentoPDF();
        doc.setNomeArquivo(nomeArquivo);
        doc.setCaminhoArquivo(caminhoFinal);
        preencher(doc, dados);
        doc.setDataUpload(LocalDateTime.now());
        doc.setUsuario(usuario);

        DocumentoPDF salvo = documentoRepository.save(doc);
        return toDTO(salvo);
    }

    @Transactional
    public DocumentoPDFDTO atualizar(Long id, DocumentoPDFDTO dados) {
        DocumentoPDF doc = buscar(id);
        String extensao = extensao(doc.getCaminhoArquivo());
        doc.setNomeArquivo(nomeDeExibicao(dados.getNomeArquivo(), doc.getNomeArquivo(), extensao));
        preencher(doc, dados);
        return toDTO(documentoRepository.save(doc));
    }

    public Long donoDe(Long id) {
        return buscar(id).getUsuario().getId();
    }

    private DocumentoPDF buscar(Long id) {
        return documentoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Documento não encontrado: " + id));
    }

    private void preencher(DocumentoPDF doc, DocumentoPDFDTO dados) {
        doc.setTipo(dados.getTipo());
        doc.setDataDocumento(dados.getDataDocumento());
        doc.setObservacoes(dados.getObservacoes());
        doc.setDataExpiracao(dados.getDataExpiracao());
        doc.setStatus(calcularStatus(dados.getDataExpiracao()));
    }

    private static String extensao(String nome) {
        String n = nome == null ? "" : nome;
        return n.substring(n.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    private static String extensaoPermitida(String nomeOriginal) {
        String ext = extensao(nomeOriginal);
        if (!TIPOS_PERMITIDOS.containsKey(ext)) {
            throw new IllegalArgumentException("Envie um arquivo PDF, JPG ou PNG.");
        }
        return ext;
    }

    /** Nome informado (ou o do arquivo), sempre com a extensão do conteúdo. */
    private static String nomeDeExibicao(String informado, String alternativa, String extensao) {
        String nome = ArmazenamentoArquivos.nomeSeguro(
                informado == null || informado.isBlank() ? alternativa : informado);
        return extensao(nome).equals(extensao) ? nome : nome + "." + extensao;
    }

    public List<DocumentoPDFDTO> listarTodos() {
        return documentoRepository.findAll()
                .stream()
                .map(doc -> {
                    doc.setStatus(calcularStatus(doc.getDataExpiracao()));
                    return toDTO(doc);
                })
                .collect(Collectors.toList());
    }

    public List<DocumentoPDFDTO> listarPorUsuario(Long usuarioId) {
        return documentoRepository.findByUsuarioId(usuarioId)
                .stream()
                .map(doc -> {
                    doc.setStatus(calcularStatus(doc.getDataExpiracao()));
                    return toDTO(doc);
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public void remover(Long id) {
        documentoRepository.findById(id).ifPresent(doc -> {
            try {
                Files.deleteIfExists(Paths.get(doc.getCaminhoArquivo()));
            } catch (IOException e) {
                e.printStackTrace();
            }
            documentoRepository.deleteById(id);
        });
    }

    @Transactional
    public DocumentoPDFDTO editarDataExpiracao(Long id, LocalDate novaData) {
        Optional<DocumentoPDF> opt = documentoRepository.findById(id);
        if (opt.isPresent()) {
            DocumentoPDF doc = opt.get();
            doc.setDataExpiracao(novaData);
            doc.setStatus(calcularStatus(novaData)); // recalcula após edição
            return toDTO(documentoRepository.save(doc));
        }
        return null;
    }

    private String calcularStatus(LocalDate dataExpiracao) {
        if (dataExpiracao == null) return "ativo";
        LocalDate hoje = LocalDate.now();
        if (dataExpiracao.isBefore(hoje)) {
            return "expirado";
        } else if (!dataExpiracao.isAfter(hoje.plusDays(30))) {
            return "prestes a vencer";
        } else {
            return "ativo";
        }
    }

    private DocumentoPDFDTO toDTO(DocumentoPDF doc) {
        DocumentoPDFDTO dto = new DocumentoPDFDTO();
        dto.setId(doc.getId());
        dto.setNomeArquivo(doc.getNomeArquivo());
        dto.setCaminhoArquivo(doc.getCaminhoArquivo());
        dto.setDataExpiracao(doc.getDataExpiracao());
        dto.setTipo(doc.getTipo());
        dto.setDataDocumento(doc.getDataDocumento());
        dto.setObservacoes(doc.getObservacoes());
        dto.setDataUpload(doc.getDataUpload());
        dto.setStatus(doc.getStatus());

        if (doc.getUsuario() != null) {
            dto.setUsuarioId(doc.getUsuario().getId());
            String role = doc.getUsuario().getRole();
            if (role != null && !role.isBlank()) {
                dto.setUsuarioRole(normalizeRole(role));
            }
        }
        return dto;
    }

    private String normalizeRole(String role) {
        String r = role.trim().toUpperCase();
        if (!r.startsWith("ROLE_")) {
            if (r.equals("ADMIN")) r = "ROLE_ADMIN";
            else if (r.equals("USER")) r = "ROLE_USER";
        }
        return r;
    }

    public List<DocumentoPDFDTO> listarPorUsuarioComFiltro(Long usuarioId, String status, String nome) {
        List<DocumentoPDF> documentos = documentoRepository.findByUsuarioId(usuarioId);

        return documentos.stream()
                .peek(doc -> doc.setStatus(calcularStatus(doc.getDataExpiracao())))
                .filter(doc -> {
                    boolean statusOK = true;
                    if (status != null && !status.isBlank()) {
                        String statusParam = status.replace("-", " ").toLowerCase();
                        statusOK = doc.getStatus() != null && doc.getStatus().equalsIgnoreCase(statusParam);
                    }

                    boolean nomeOK = true;
                    if (nome != null && !nome.isBlank()) {
                        String n = doc.getNomeArquivo() == null ? "" : doc.getNomeArquivo();
                        nomeOK = n.toLowerCase().contains(nome.toLowerCase());
                    }

                    return statusOK && nomeOK;
                })
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    public ResponseEntity<Resource> abrirDocumentoComoResource(Long id) {
        DocumentoPDF doc = buscar(id);
        Path path = Paths.get(doc.getCaminhoArquivo());
        Resource resource = new FileSystemResource(path);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(doc.getNomeArquivo(), StandardCharsets.UTF_8).build().toString())
                .contentType(TIPOS_PERMITIDOS.getOrDefault(extensao(doc.getCaminhoArquivo()),
                        MediaType.APPLICATION_OCTET_STREAM))
                .body(resource);
    }

    public Page<DocumentoPDFDTO> listarPorUsuarioComFiltroPaginado(Long usuarioId, String status, String nome, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        String statusFiltro = (status == null || status.isEmpty()) ? "" : status.replace("-", " ").toLowerCase();
        String nomeFiltro   = (nome == null || nome.isEmpty())   ? "" : nome.toLowerCase();

        Page<DocumentoPDF> documentos = documentoRepository
                .findByUsuarioIdAndStatusIgnoreCaseContainingAndNomeArquivoIgnoreCaseContaining(
                        usuarioId, statusFiltro, nomeFiltro, pageable);

        return documentos.map(doc -> {
            String statusRecalculado = calcularStatus(doc.getDataExpiracao());
            if (doc.getStatus() == null || !statusRecalculado.equalsIgnoreCase(doc.getStatus())) {
                doc.setStatus(statusRecalculado);
                documentoRepository.save(doc);
            }
            return toDTO(doc);
        });
    }

    @Scheduled(cron = "0 0 14 * * *") // Todos os dias às 14h
    @Transactional
    public void atualizarStatusTodosOsDocumentos() {
        List<DocumentoPDF> documentos = documentoRepository.findAll();

        for (DocumentoPDF doc : documentos) {
            String novoStatus = calcularStatus(doc.getDataExpiracao());
            if (doc.getStatus() == null || !novoStatus.equalsIgnoreCase(doc.getStatus())) {
                doc.setStatus(novoStatus);
                documentoRepository.save(doc);
            }
        }
        System.out.println("[AGENDADO] Verificação e atualização de status concluída às 14h.");
    }
}
