package com.airtribe.recruiter;

import org.springframework.boot.SpringApplication;

public class TestResumeMatcherAgentApplication {

	public static void main(String[] args) {
		SpringApplication.from(ResumeMatcherAgentApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
