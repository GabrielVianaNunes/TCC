package com.zeiss.pilot.controller;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.zeiss.pilot.dto.DocumentoPDFDTO;
import com.zeiss.pilot.entity.Usuario;
import com.zeiss.pilot.service.DocumentoPDFService;
import com.zeiss.pilot.service.UsuarioService;

@RestController
@RequestMapping("/api/documentos")
public class DocumentoPDFController {

    private final DocumentoPDFService service;

    private final UsuarioService usuarioService;

    public DocumentoPDFController(DocumentoPDFService service, UsuarioService usuarioService) {
        this.service = service;
        this.usuarioService = usuarioService;
    }

    @PostMapping("/upload")
    @PreAuthorize("hasAnyRole('ADMIN', 'GESTOR')")
    public ResponseEntity<DocumentoPDFDTO> upload(
            @RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataExpiracao,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataDocumento,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) String nome,
            @RequestParam(required = false) String observacoes
    ) throws IOException {
        Usuario dono = usuarioId == null ? usuarioLogado() : usuarioService.buscarEntidade(usuarioId);

        DocumentoPDFDTO dados = new DocumentoPDFDTO();
        dados.setTipo(tipo);
        dados.setNomeArquivo(nome);
        dados.setDataDocumento(dataDocumento);
        dados.setDataExpiracao(dataExpiracao);
        dados.setObservacoes(observacoes);
        return ResponseEntity.ok(service.salvarDocumento(arquivo, dados, dono));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'GESTOR')")
    public DocumentoPDFDTO atualizar(@PathVariable Long id, @RequestBody DocumentoPDFDTO dados) {
        return service.atualizar(id, dados);
    }

    @GetMapping("/usuario/{usuarioId}")
    public List<DocumentoPDFDTO> listarPorUsuario(@PathVariable Long usuarioId) {
        exigirDonoOuGestao(usuarioId);
        return service.listarPorUsuario(usuarioId);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DocumentoPDFDTO>> listar() {
        return ResponseEntity.ok(service.listarTodos());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'GESTOR')")
    public ResponseEntity<Void> remover(@PathVariable Long id) {
        service.remover(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/expiracao")
    @PreAuthorize("hasRole('ADMIN')")
    public DocumentoPDFDTO atualizarExpiracao(
            @PathVariable Long id,
            @RequestParam("data") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data
    ) {
        return service.editarDataExpiracao(id, data);
    }

    @GetMapping("/usuario/meus")
    @PreAuthorize("hasRole('ADMIN')")
    public Page<DocumentoPDFDTO> listarMeusDocumentos(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String nome,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Usuario usuario = usuarioService.buscarPorEmail(email);
        return service.listarPorUsuarioComFiltroPaginado(usuario.getId(), status, nome, page, size);
    }

    @GetMapping("/abrir/{id}")
    public ResponseEntity<Resource> abrirDocumento(@PathVariable Long id) {
        exigirDonoOuGestao(service.donoDe(id));
        return service.abrirDocumentoComoResource(id);
    }

    private Usuario usuarioLogado() {
        return usuarioService.buscarPorEmail(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    /** Há atestado médico entre os tipos: cada um só vê o seu; Gestor e Admin veem todos. */
    private void exigirDonoOuGestao(Long donoId) {
        boolean gestao = SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_GESTOR"));
        if (!gestao && !usuarioLogado().getId().equals(donoId)) {
            throw new AccessDeniedException("Sem permissão para ver este documento.");
        }
    }
}
