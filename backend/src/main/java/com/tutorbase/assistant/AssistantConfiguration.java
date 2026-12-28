package com.tutorbase.assistant;

import com.tutorbase.identity.IdentityProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AssistantProperties.class)
class AssistantConfiguration {

    @Bean
    ApiKeyCipher apiKeyCipher(AssistantProperties properties, IdentityProperties identity) {
        String secret = properties.encryptionKey() == null || properties.encryptionKey().isBlank()
                ? identity.csrfSecret()
                : properties.encryptionKey();
        return new ApiKeyCipher(secret);
    }

    @Bean
    AiChatClient aiChatClient(AssistantProperties properties, ObjectMapper objectMapper) {
        return new OpenAiCompatibleChatClient(properties, objectMapper);
    }
}