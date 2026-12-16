package com.zeiss.pilot.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.zeiss.pilot.entity.Amostra;
import com.zeiss.pilot.repository.AmostraRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@WithMockUser(roles = "ESTAGIARIO")
class AmostraTermoAnexoTest {

    @TempDir
    static Path pasta;

    @DynamicPropertySource
    static void armazenamento(DynamicPropertyRegistry registry) {
        registry.add("storage.pdf.base-path", () -> pasta.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired AmostraRepository amostras;
    @Autowired com.zeiss.pilot.repository.UsuarioRepository usuarios;
    @Autowired com.zeiss.pilot.service.ClienteService clienteService;

    private Long id;

    @BeforeEach
    void criarAmostra() {
        Amostra a = new Amostra();
        a.setDataEntrada(LocalDate.now());
        a.setHorario("09:00");
        a.setDescricao("Peça com termo");
        a.setQuantidade(1);
        a.setUnidade("unidade");
        a.setStatus("Em custódia");
        id = amostras.save(a).getId();
    }

    private void anexar(String nome) throws Exception {
        mvc.perform(multipart("/api/amostras/" + id + "/termo")
                        .file(new MockMultipartFile("file", nome, null, "conteudo".getBytes()))
                        .param("obs", "assinado pelo cliente").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.termoAnexo.nome").value("termo.pdf"))
                .andExpect(jsonPath("$.termoAnexo.obs").value("assinado pelo cliente"))
                .andExpect(jsonPath("$.termoAnexo.caminho").doesNotExist());
    }

    @Test
    void anexaEDevolveOMesmoArquivo() throws Exception {
        anexar("termo.pdf");

        mvc.perform(get("/api/amostras/" + id + "/termo"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes("conteudo".getBytes()))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("termo.pdf")));
        assertThat(Path.of(amostras.findById(id).orElseThrow().getTermoAnexo())).startsWith(pasta).exists();
    }

    @Test
    void nomeComCaminhoNaoEscapaDaPasta() throws Exception {
        anexar("../../termo.pdf");

        assertThat(Path.of(amostras.findById(id).orElseThrow().getTermoAnexo()).normalize()).startsWith(pasta);
    }

    @Test
    void editarAAmostraMantemOAnexo() throws Exception {
        anexar("termo.pdf");
        String caminho = amostras.findById(id).orElseThrow().getTermoAnexo();

        var usuario = new com.zeiss.pilot.entity.Usuario();
        usuario.setNome("Recebedor Termo");
        usuario.setEmail("recebedor.termo@exemplo.test");
        usuario.setSenha("x");
        usuario.setCargo("GESTOR");
        usuario.setRole("GESTOR");
        usuario = usuarios.save(usuario);
        var novo = new com.zeiss.pilot.dto.ClienteDTO();
        novo.setNome("Cliente Termo");
        novo.setCpfOuCnpj("52998224725");
        novo.setEmail("cliente.termo@exemplo.test");
        novo.setTelefone("62999999999");
        novo.setEndereco("Rua A");
        var cliente = clienteService.criar(novo);
        mvc.perform(put("/api/amostras/" + id).contentType(MediaType.APPLICATION_JSON).with(csrf()).content("""
                        {"dataEntrada":"2026-01-10","horario":"10:00","descricao":"editada","quantidade":1,
                         "unidade":"unidade","responsavelId":%d,"clienteId":%d}
                        """.formatted(usuario.getId(), cliente.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.termoAnexo.nome").value("termo.pdf"));
        assertThat(amostras.findById(id).orElseThrow().getTermoAnexo()).isEqualTo(caminho);
    }

    @Test
    void recusaTipoDeArquivoNaoPermitido() throws Exception {
        mvc.perform(multipart("/api/amostras/" + id + "/termo")
                        .file(new MockMultipartFile("file", "virus.exe", null, new byte[] {1}))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void amostraSemTermoRetorna404() throws Exception {
        mvc.perform(get("/api/amostras/" + id + "/termo")).andExpect(status().isNotFound());
    }
}
