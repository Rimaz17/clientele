package dev.rimaz.clientele.auth.choreo;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChoreoConfig {

    @Bean
    public ChoreoTokenVerifier choreoTokenVerifier(ChoreoProperties properties) {
        return properties.isEnabled()
                ? new ChoreoTokenVerifier(ChoreoJwtDecoders.remote(properties))
                : ChoreoTokenVerifier.disabled();
    }
}
