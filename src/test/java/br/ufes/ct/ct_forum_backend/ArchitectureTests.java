package br.ufes.ct.ct_forum_backend;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

@AnalyzeClasses(packages = "br.ufes.ct.ct_forum_backend", importOptions = DoNotIncludeTests.class)
class ArchitectureTests {

	@ArchTest
	static final ArchRule LAYERS = layeredArchitecture()
			.consideringAllDependencies()
			.layer("Presentation").definedBy("..presentation..", "..error..", "..security..")
			.layer("Application").definedBy("..application..")
			.layer("Persistence").definedBy("..persistence..")
			.layer("Domain").definedBy("..domain..")
			.whereLayer("Presentation").mayNotBeAccessedByAnyLayer()
			.whereLayer("Application").mayOnlyBeAccessedByLayers("Presentation")
			.whereLayer("Persistence").mayOnlyBeAccessedByLayers("Application")
			.whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Persistence");

	@ArchTest
	static final ArchRule SPRING_WEB_ONLY_IN_PRESENTATION = noClasses()
			.that().resideOutsideOfPackages(
					"br.ufes.ct.ct_forum_backend..presentation..",
					"br.ufes.ct.ct_forum_backend..error..",
					"br.ufes.ct.ct_forum_backend..security..")
			.should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..");

	@ArchTest
	static final ArchRule PRESENTATION_MUST_NOT_ACCESS_DOMAIN_OR_PERSISTENCE = noClasses()
			.that().resideInAnyPackage(
					"br.ufes.ct.ct_forum_backend..presentation..",
					"br.ufes.ct.ct_forum_backend..error..",
					"br.ufes.ct.ct_forum_backend..security..")
			.should().dependOnClassesThat()
			.resideInAnyPackage(
					"br.ufes.ct.ct_forum_backend..domain..",
					"br.ufes.ct.ct_forum_backend..persistence..");

	@ArchTest
	static final ArchRule APPLICATION_MUST_NOT_ACCESS_PRESENTATION = noClasses()
			.that().resideInAnyPackage("br.ufes.ct.ct_forum_backend..application..")
			.should().dependOnClassesThat()
			.resideInAnyPackage(
					"br.ufes.ct.ct_forum_backend..presentation..",
					"br.ufes.ct.ct_forum_backend..error..",
					"br.ufes.ct.ct_forum_backend..security..");

	@ArchTest
	static final ArchRule DOMAIN_MUST_NOT_ACCESS_OUTER_LAYERS = noClasses()
			.that().resideInAnyPackage("br.ufes.ct.ct_forum_backend..domain..")
			.should().dependOnClassesThat()
			.resideInAnyPackage(
					"br.ufes.ct.ct_forum_backend..application..",
					"br.ufes.ct.ct_forum_backend..presentation..",
					"br.ufes.ct.ct_forum_backend..persistence..");

	@ArchTest
	static final ArchRule DOMAIN_MUST_NOT_ACCESS_SPRING = noClasses()
			.that().resideInAnyPackage("br.ufes.ct.ct_forum_backend..domain..")
			.should().dependOnClassesThat().resideInAnyPackage("org.springframework..");

	@ArchTest
	static final ArchRule PERSISTENCE_MUST_NOT_ACCESS_APPLICATION_OR_PRESENTATION = noClasses()
			.that().resideInAnyPackage("br.ufes.ct.ct_forum_backend..persistence..")
			.should().dependOnClassesThat()
			.resideInAnyPackage(
					"br.ufes.ct.ct_forum_backend..application..",
					"br.ufes.ct.ct_forum_backend..presentation..",
					"br.ufes.ct.ct_forum_backend..error..",
					"br.ufes.ct.ct_forum_backend..security..");

	@ArchTest
	static final ArchRule SPRING_DATA_ONLY_IN_PERSISTENCE = noClasses()
			.that().resideOutsideOfPackages("br.ufes.ct.ct_forum_backend..persistence..")
			.should().dependOnClassesThat()
			.resideInAnyPackage("org.springframework.data.repository..", "org.springframework.data.jpa..");

	@ArchTest
	static final ArchRule JPA_MAPPING_ONLY_IN_DOMAIN_OR_PERSISTENCE = noClasses()
			.that().resideOutsideOfPackages(
					"br.ufes.ct.ct_forum_backend..domain..",
					"br.ufes.ct.ct_forum_backend..persistence..")
			.should().dependOnClassesThat()
			.resideInAnyPackage("jakarta.persistence..", "org.hibernate..");
}
