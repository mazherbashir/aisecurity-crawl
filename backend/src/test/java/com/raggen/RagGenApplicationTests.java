package com.raggen;

import com.raggen.model.Project;
import com.raggen.repository.ProjectRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RagGenApplicationTests {

    @Autowired
    private ProjectRepository projectRepository;

    @Test
    void contextLoadsAndPersistsProjectToH2() {
        Project saved = projectRepository.save(new Project("Smoke Test Project", "https://example.com"));
        assertThat(saved.getId()).isNotNull();
        assertThat(projectRepository.findById(saved.getId())).isPresent();
    }
}
