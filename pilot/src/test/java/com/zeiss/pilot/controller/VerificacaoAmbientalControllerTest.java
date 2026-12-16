package com.zeiss.pilot.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.zeiss.pilot.entity.Usuario;
import com.zeiss.pilot.repository.UsuarioRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class VerificacaoAmbientalControllerTest {

    private static final String URL = "/api/verificacoes-ambientais";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @BeforeEach
    void setUp() {
        Usuario u = new Usuario();
        u.setNome("Responsavel Cadastrado");
        u.setEmail("responsavel.verif@zeiss.com");
        u.setSenha("x");
        u.setRole("ESTAGIARIO");
        usuarioRepository.save(u);
    }

    private MockHttpServletRequestBuilder registrar(String responsavel) {
        return post(URL).contentType(MediaType.APPLICATION_JSON).content(
                "{\"responsavel\":\"" + responsavel + "\",\"periodo\":\"manha\",\"temperatura\":20,"
                        + "\"umidade\":50,\"dataHora\":\"2026-12-16T10:00:00\"}")
                .with(csrf());
    }

    @ParameterizedTest
    @ValueSource(strings = { "ADMIN", "GESTOR", "TECNICO", "ESTAGIARIO" })
    void todosOsPerfisListamOsResponsaveisERegistram(String papel) throws Exception {
        var quem = user("responsavel.verif@zeiss.com").roles(papel);

        mvc.perform(get(URL + "/responsaveis").with(quem))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasItem("Responsavel Cadastrado")));
        mvc.perform(registrar("Responsavel Cadastrado").with(quem))
                .andExpect(status().isOk());
    }

    @Test
    void recusaResponsavelSemCadastro() throws Exception {
        mvc.perform(registrar("Fulano de Fora").with(user("responsavel.verif@zeiss.com").roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }
}
