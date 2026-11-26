package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.dto.AnimalRecipientResponse;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.AnimalRecipientType;
import kg.attractor.sapargo.service.impl.DeliveryRecipientService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DeliveryRecipientController.class)
@Import({SecurityConfig.class,SecurityErrorWriter.class,ApiExceptionHandler.class})
class DeliveryRecipientControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean DeliveryRecipientService service;

    @ParameterizedTest @ValueSource(strings={"cargo-requests","parcel-orders","parcel-requests","free-transport-requests"})
    void privateEndpointsRequireSessionAndCsrfAndNeverCacheContacts(String kind) throws Exception {
        UUID id=UUID.randomUUID();String path="/api/"+kind+"/"+id+"/recipient";
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.phone").doesNotExist());
        verifyNoInteractions(service);
        var value=new AnimalRecipientResponse(AnimalRecipientType.OTHER,"Лейла","+996755123456",null,true);
        when(service.get(kind,id)).thenReturn(value);
        mvc.perform(get(path).with(user("sender"))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.phone").value("+996755123456"));
        mvc.perform(patch(path).with(user("sender")).contentType("application/json").content("{\"recipient\":{\"type\":\"SENDER\"}}"))
                .andExpect(status().isForbidden());
        when(service.update(eq(kind),eq(id),any())).thenReturn(value);
        mvc.perform(patch(path).with(user("sender")).with(csrf()).contentType("application/json").content("{\"recipient\":{\"type\":\"SENDER\"}}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
    }
}
