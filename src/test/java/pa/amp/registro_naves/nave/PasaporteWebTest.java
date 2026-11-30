package pa.amp.registro_naves.nave;
import static org.hamcrest.Matchers.containsString;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.nio.charset.StandardCharsets;
import static org.assertj.core.api.Assertions.assertThat;
import pa.amp.registro_naves.config.SecurityConfig;
import pa.amp.registro_naves.patente.PatenteController;
import pa.amp.registro_naves.patente.PatenteService;

/**
 * HU-27 (Navecitas ID): la página del pasaporte digital solo la abren los
 * roles de lectura. Los datos siguen protegidos por sus propias API
 * (exigirLectura / exigirPropia); aquí solo se prueba la regla de la página.
 */
@WebMvcTest(controllers = PatenteController.class)
@Import(SecurityConfig.class)
class PasaporteWebTest {

    @Autowired MockMvc mvc;
    @MockitoBean PatenteService patentes;
    @MockitoBean UserDetailsService usuarios;

    
    @Test
    void agenteDgmmYAuditorAbrenElPasaporte() throws Exception {

        for (String rol : new String[] {
                "AGENTE_NAVIERO",
                "FUNCIONARIO_DGMM",
                "AUDITOR"
        }) {

            mvc.perform(
                    get("/pasaporte.html")
                        .with(user("u-" + rol).roles(rol))
                )
                .andExpect(status().isOk())
                .andExpect(resultado -> {

                    String html = resultado.getResponse()
                            .getContentAsString(StandardCharsets.UTF_8);

                    assertThat(html)
                            .contains("Pasaporte digital marítimo");

                    assertThat(html)
                            .contains("Sin validez oficial");
                });
        }
    }


    @Test
    void administradorNoAbreElPasaporte() throws Exception {
        mvc.perform(get("/pasaporte.html").with(user("admin").roles("ADMINISTRADOR")))
            .andExpect(status().isForbidden());
    }

    @Test
    void sinSesionVaAlLogin() throws Exception {
        mvc.perform(get("/pasaporte.html")).andExpect(status().is3xxRedirection());
    }
}
