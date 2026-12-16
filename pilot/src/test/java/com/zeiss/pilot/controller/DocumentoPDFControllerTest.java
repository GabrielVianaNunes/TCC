package com.zeiss.pilot.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.zeiss.pilot.entity.Usuario;
import com.zeiss.pilot.repository.UsuarioRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DocumentoPDFControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    private Usuario dono;
    private Usuario outro;

    @BeforeEach
    void setUp() {
        dono = criar("dono.doc@zeiss.com");
        outro = criar("outro.doc@zeiss.com");
        criar("gestor.doc@zeiss.com");
    }

    private Usuario criar(String email) {
        Usuario u = new Usuario();
        u.setNome("Usuario Documento");
        u.setEmail(email);
        u.setSenha("x");
        u.setRole("TECNICO");
        return usuarioRepository.save(u);
    }

    private RequestPostProcessor gestor() {
        return user("gestor.doc@zeiss.com").roles("GESTOR");
    }

    private RequestPostProcessor tecnico(Usuario u) {
        return user(u.getEmail()).roles("TECNICO");
    }

    private Integer anexar(String nomeArquivo) throws Exception {
        String corpo = mvc.perform(multipart("/api/documentos/upload")
                        .file(new MockMultipartFile("arquivo", nomeArquivo, "image/png", "x".getBytes()))
                        .param("usuarioId", dono.getId().toString())
                        .param("tipo", "NR-10")
                        .param("nome", "Certificado NR-10")
                        .param("dataDocumento", "2026-01-15")
                        .param("observacoes", "turma 2")
                        .with(gestor()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuarioId").value(dono.getId()))
                .andExpect(jsonPath("$.tipo").value("NR-10"))
                .andExpect(jsonPath("$.nomeArquivo").value("Certificado NR-10.png"))
                .andExpect(jsonPath("$.status").value("ativo"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(corpo, "$.id");
    }

    @Test
    void gestorAnexaParaOutroUsuarioSemValidade() throws Exception {
        anexar("cert.png");

        mvc.perform(get("/api/documentos/usuario/" + dono.getId()).with(gestor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].dataDocumento").value("2026-01-15"))
                .andExpect(jsonPath("$[0].observacoes").value("turma 2"));
    }

    @Test
    void donoVeEAbreOProprioDocumentoComOTipoCerto() throws Exception {
        Integer id = anexar("cert.png");

        mvc.perform(get("/api/documentos/usuario/" + dono.getId()).with(tecnico(dono)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/documentos/abrir/" + id).with(tecnico(dono)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));
    }

    @Test
    void outroUsuarioNaoVeNemAbre() throws Exception {
        Integer id = anexar("cert.png");

        mvc.perform(get("/api/documentos/usuario/" + dono.getId()).with(tecnico(outro)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/documentos/abrir/" + id).with(tecnico(outro)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/documentos/" + id).with(tecnico(dono)).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void gestorEditaERemove() throws Exception {
        Integer id = anexar("cert.png");

        mvc.perform(put("/api/documentos/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"NR-12\",\"nomeArquivo\":\"Novo nome\",\"dataDocumento\":\"2026-02-01\"}")
                        .with(gestor()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("NR-12"))
                .andExpect(jsonPath("$.nomeArquivo").value("Novo nome.png"));
        mvc.perform(delete("/api/documentos/" + id).with(gestor()).with(csrf()))
                .andExpect(status().isNoContent());
    }

    @Test
    void recusaTipoDeArquivoNaoPermitido() throws Exception {
        mvc.perform(multipart("/api/documentos/upload")
                        .file(new MockMultipartFile("arquivo", "pagina.html", "text/html", "x".getBytes()))
                        .with(gestor()).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void naoExcluiUsuarioQueTemDocumentos() throws Exception {
        anexar("cert.png");

        mvc.perform(delete("/api/usuarios/" + dono.getId())
                        .with(user("gestor.doc@zeiss.com").roles("ADMIN")).with(csrf()))
                .andExpect(status().isBadRequest());
    }
}
