package com.airtribe.recruiter.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class CandidateRepositoryQueryTest {

    @Test
    void findAllWithSkills_usesDistinctLeftJoinFetchOrderedNewestFirst() throws NoSuchMethodException {
        // Arrange
        Method method = CandidateRepository.class.getMethod("findAllWithSkills");

        // Act
        Query query = method.getAnnotation(Query.class);

        // Assert
        assertThat(query).isNotNull();
        String jpql = query.value().replaceAll("\\s+", " ").trim().toUpperCase();
        assertThat(jpql)
                .contains("DISTINCT")
                .contains("LEFT JOIN FETCH C.SKILLS")
                .contains("ORDER BY C.CREATEDAT DESC");
    }

    @Test
    void applicationProperties_locksPostgresTo5432AndDisablesOpenInView() throws IOException {
        // Arrange
        Properties props = new Properties();
        try (var in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            // Act
            props.load(in);
        }

        // Assert
        assertThat(props.getProperty("spring.docker.compose.enabled")).isEqualTo("false");
        assertThat(props.getProperty("spring.jpa.open-in-view")).isEqualTo("false");
        assertThat(props.getProperty("spring.datasource.url"))
                .contains("localhost:5432/resume_matcher");
        assertThat(props.getProperty("spring.devtools.restart.enabled")).isEqualTo("true");
    }

    @Test
    void composeYaml_bindsPort5432AndUsesResumeMatcherDb() throws IOException {
        // Arrange / Act
        String compose = Files.readString(Path.of("compose.yaml"));

        // Assert
        assertThat(compose)
                .contains("5432:5432")
                .contains("resume_matcher");
    }
}
