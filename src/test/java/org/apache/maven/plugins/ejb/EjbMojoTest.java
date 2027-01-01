/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.ejb;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.apache.maven.api.plugin.testing.Basedir;
import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.ejb.stub.MavenProjectResourcesStub;
import org.apache.maven.plugins.ejb.utils.JarContentChecker;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.apache.maven.api.plugin.testing.MojoExtension.setVariableValueToObject;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * EJB plugin Test Case
 */
@MojoTest
@Basedir("/unit/ejbmojotest")
class EjbMojoTest {

    @TempDir
    Path tempDir;

    static final String DEFAULT_JAR_NAME = "testJar";

    /**
     * check test environment
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testTestEnvironment(EjbMojo mojo) throws Exception {
        // Perform lookup on the Mojo to make sure everything is ok
        assertNotNull(mojo);
    }

    /**
     * Basic jar creation test.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testDefaultWithoutClientJar(EjbMojo mojo) throws Exception {
        final MavenProjectResourcesStub project = createTestProject("default-noclient");
        lookupMojoWithDefaultSettings(mojo, project);

        setupDefaultProject(project);

        setVariableValueToObject(mojo, "generateClient", Boolean.FALSE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, false);
    }

    /**
     * Classified jar creation test.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testClassifiedJarWithoutClientJar(EjbMojo mojo) throws Exception {
        final MavenProjectResourcesStub project = createTestProject("classified-noclient");
        lookupMojoWithDefaultSettings(mojo, project);

        setupDefaultProject(project);

        setVariableValueToObject(mojo, "generateClient", Boolean.FALSE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");
        setVariableValueToObject(mojo, "classifier", "classified");

        mojo.execute();

        assertJarCreation(project, true, false, "classified");
    }

    /**
     * Basic jar creation test with client jar.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testDefaultWithClientJar(EjbMojo mojo) throws Exception {
        final MavenProjectResourcesStub project = createTestProject("default-client");
        lookupMojoWithDefaultSettings(mojo, project);

        setupDefaultProject(project);

        setVariableValueToObject(mojo, "generateClient", Boolean.TRUE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, true);
    }

    /**
     * Classified jar creation test with client jar.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testClassifiedJarWithClientJar(EjbMojo mojo) throws Exception {
        final MavenProjectResourcesStub project = createTestProject("classified-client");
        lookupMojoWithDefaultSettings(mojo, project);

        setupDefaultProject(project);

        setVariableValueToObject(mojo, "generateClient", Boolean.TRUE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");
        setVariableValueToObject(mojo, "classifier", "classified");
        setVariableValueToObject(mojo, "clientClassifier", "classified-client");

        mojo.execute();

        assertJarCreation(project, true, true, "classified");
    }

    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testRejectsCollidingArchivePathsBeforeWriting(EjbMojo mojo) throws Exception {
        MavenProjectResourcesStub project = createTestProject("colliding-archives");
        lookupMojoWithDefaultSettings(mojo, project);
        setupDefaultProject(project);
        setVariableValueToObject(mojo, "classifier", EjbMojo.DEFAULT_CLIENT_CLASSIFIER);
        setVariableValueToObject(mojo, "generateClient", true);

        assertThrows(MojoExecutionException.class, mojo::execute);
        assertFalse(Files.exists(Paths.get(project.getBuild().getDirectory(), DEFAULT_JAR_NAME + "-client.jar")));
    }

    /**
     * Default ejb jar inclusion and exclusion test.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testDefaultInclusionsExclusions(EjbMojo mojo) throws Exception {

        final MavenProjectResourcesStub project = createTestProject("includes-excludes-default");
        lookupMojoWithDefaultSettings(mojo, project);

        // put this on the target output dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppBean.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppCMP.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppSession.class", MavenProjectResourcesStub.OUTPUT_FILE);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.FALSE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, false);
        assertJarContent(
                project,
                new String[] {
                    "META-INF/MANIFEST.MF",
                    "META-INF/ejb-jar.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.properties",
                    "org/sample/ejb/AppBean.class",
                    "org/sample/ejb/AppCMP.class",
                    "org/sample/ejb/AppSession.class"
                },
                null);
    }

    /**
     * Client jar default inclusion and exclusion test.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testClientJarDefaultInclusionsExclusions(EjbMojo mojo) throws Exception {

        final MavenProjectResourcesStub project = createTestProject("includes-excludes-client");
        lookupMojoWithDefaultSettings(mojo, project);

        // put this on the target output dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppBean.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppCMP.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppSession.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppStub.class", MavenProjectResourcesStub.OUTPUT_FILE);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.TRUE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, true);
        assertClientJarContent(
                project,
                new String[] {
                    "META-INF/MANIFEST.MF",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.properties",
                    "org/sample/ejb/AppStub.class"
                },
                new String[] {
                    "META-INF/ejb-jar.xml",
                    "org/sample/ejb/AppBean.class",
                    "org/sample/ejb/AppCMP.class",
                    "org/sample/ejb/AppSession.class"
                });
    }

    /**
     * Client jar inclusion test.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testClientJarInclusions(EjbMojo mojo) throws Exception {
        final List<String> inclusions = new LinkedList<>();
        inclusions.add("**/*Include.class");

        final MavenProjectResourcesStub project = createTestProject("client-includes");
        lookupMojoWithSettings(mojo, project, inclusions, new LinkedList<>(), null);

        // put this on the target output dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppInclude.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppExclude.class", MavenProjectResourcesStub.OUTPUT_FILE);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.TRUE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, true);
        assertClientJarContent(
                project,
                new String[] {
                    "META-INF/MANIFEST.MF",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.properties",
                    "org/sample/ejb/AppInclude.class"
                },
                new String[] {"META-INF/ejb-jar.xml", "org/sample/ejb/AppExclude.class"});
    }

    /**
     * Client jar exclusions test.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testClientJarExclusions(EjbMojo mojo) throws Exception {

        final List<String> exclusions = new LinkedList<>();
        exclusions.add("**/*Exclude.class");

        final MavenProjectResourcesStub project = createTestProject("client-excludes");
        lookupMojoWithSettings(mojo, project, new LinkedList<>(), exclusions, null);

        // put this on the target output dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppInclude.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppExclude.class", MavenProjectResourcesStub.OUTPUT_FILE);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.TRUE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, true);
        assertClientJarContent(
                project,
                new String[] {
                    "META-INF/MANIFEST.MF",
                    // custom excludes replace the default ones, which contain the deployment descriptor
                    "META-INF/ejb-jar.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.properties",
                    "org/sample/ejb/AppInclude.class"
                },
                new String[] {"org/sample/ejb/AppExclude.class"});
    }

    /**
     * Main jar exclusions test.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testMainJarExclusions(EjbMojo mojo) throws Exception {
        final List<String> exclusions = new LinkedList<>();
        exclusions.add("**/*Exclude.class");

        final MavenProjectResourcesStub project = createTestProject("main-excludes");
        lookupMojoWithSettings(mojo, project, new LinkedList<>(), new LinkedList<>(), exclusions);

        // put this on the target output dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppInclude.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppExclude.class", MavenProjectResourcesStub.OUTPUT_FILE);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.TRUE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, true);
        assertJarContent(
                project,
                new String[] {
                    "META-INF/MANIFEST.MF",
                    // the deployment descriptor is always added to the main jar
                    "META-INF/ejb-jar.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.properties",
                    "org/sample/ejb/AppInclude.class"
                },
                new String[] {"org/sample/ejb/AppExclude.class"});
    }

    /**
     * Client jar inclusion test with a sub-package.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testClientJarInclusionsWithSubPackage(EjbMojo mojo) throws Exception {
        final List<String> inclusions = new LinkedList<>();
        inclusions.add("org/sample/ejb/*.class");

        final MavenProjectResourcesStub project = createTestProject("client-includes-subpackage");

        lookupMojoWithSettings(mojo, project, inclusions, new LinkedList<>(), null);

        // put this on the target output dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/App.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/impl/AppImpl.class", MavenProjectResourcesStub.OUTPUT_FILE);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.TRUE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, true);
        assertClientJarContent(
                project,
                new String[] {
                    "META-INF/MANIFEST.MF",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.properties",
                    "org/sample/ejb/App.class"
                },
                new String[] {"META-INF/ejb-jar.xml", "org/sample/ejb/impl/AppImpl.class", "org/sample/ejb/impl"});
    }

    /**
     * Client jar exclusions test that leaves an empty package.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testClientJarExclusionsWithEmptyPackage(EjbMojo mojo) throws Exception {

        final LinkedList<String> exclusions = new LinkedList<>();
        exclusions.add("org/sample/ejb/**");

        final MavenProjectResourcesStub project = createTestProject("client-excludes-emptypackage");
        lookupMojoWithSettings(mojo, project, new LinkedList<>(), exclusions, null);

        // put this on the target output dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb/AppOne.class", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("org/sample/ejb2/AppTwo.class", MavenProjectResourcesStub.OUTPUT_FILE);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.TRUE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        mojo.execute();

        assertJarCreation(project, true, true);

        // We check that the created jar does not contain the org/sample/ejb package empty
        assertClientJarContent(
                project,
                new String[] {
                    "META-INF/MANIFEST.MF",
                    // custom excludes replace the default ones, which contain the deployment descriptor
                    "META-INF/ejb-jar.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.xml",
                    "META-INF/maven/org.apache.maven.test/maven-test-plugin/pom.properties",
                    "org/sample/ejb2/AppTwo.class"
                },
                new String[] {"org/sample/ejb/AppOne.class", "org/sample/ejb"});
    }

    /**
     * Tests if the mojo throws an exception when the EJB version is &lt; 3.0 and no deployment descriptor is present.
     * The case with deployment descriptor present is covered by previous tests.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testEjbComplianceVersionTwoDotOneWithoutDescriptor(EjbMojo mojo) throws Exception {
        final MavenProjectResourcesStub project = createTestProject("compliance-nodescriptor-2.1");
        lookupMojoWithDefaultSettings(mojo, project);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.FALSE);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");

        assertThrows(
                MojoExecutionException.class,
                mojo::execute,
                "Exception should be thrown: No deployment descriptor present.");
    }

    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testDescriptorPath(EjbMojo mojo) throws Exception {
        MavenProjectResourcesStub project = createTestProject("review-path");
        lookupMojoWithDefaultSettings(mojo, project);
        project.addFile("alternate/custom.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);
        project.setupBuildEnvironment();
        setVariableValueToObject(mojo, "ejbJar", "alternate/custom.xml");
        setVariableValueToObject(mojo, "ejbVersion", "2.1");
        mojo.execute();
        try (JarFile jar = new JarFile(project.getArtifact().getFile())) {
            assertNotNull(jar.getJarEntry(EjbMojo.DEFAULT_EJBJAR));
        }
    }

    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testFilteredCustomDescriptorReplacesDefaultDescriptor(EjbMojo mojo) throws Exception {
        MavenProjectResourcesStub project = createTestProject("filtered-custom-descriptor");
        lookupMojoWithDefaultSettings(mojo, project);
        String customPath = "alternate/custom.xml";
        project.addFile(customPath, MavenProjectResourcesStub.OUTPUT_FILE);
        setupDefaultProject(project);

        Path source = Paths.get(project.getBuild().getOutputDirectory());
        String template = "<ejb-jar><description>@descriptorDescription@</description></ejb-jar>";
        String fallback = "<ejb-jar><description>fallback</description></ejb-jar>";
        Files.write(source.resolve(customPath), template.getBytes(StandardCharsets.UTF_8));
        Files.write(source.resolve(EjbMojo.DEFAULT_EJBJAR), fallback.getBytes(StandardCharsets.UTF_8));
        project.getProperties().setProperty("descriptorDescription", "filtered");
        setVariableValueToObject(mojo, "ejbJar", customPath);
        setVariableValueToObject(mojo, "ejbVersion", "2.1");
        setVariableValueToObject(mojo, "filterDeploymentDescriptor", true);

        mojo.execute();

        try (JarFile jar = new JarFile(project.getArtifact().getFile())) {
            JarEntry descriptor = jar.getJarEntry(EjbMojo.DEFAULT_EJBJAR);
            assertNotNull(descriptor);
            assertNull(jar.getJarEntry(customPath));
            assertEquals(
                    1L,
                    jar.stream()
                            .filter(entry -> EjbMojo.DEFAULT_EJBJAR.equals(entry.getName()))
                            .count());
            try (BufferedReader reader =
                    new BufferedReader(new InputStreamReader(jar.getInputStream(descriptor), StandardCharsets.UTF_8))) {
                assertEquals("<ejb-jar><description>filtered</description></ejb-jar>", reader.readLine());
            }
        }
        assertEquals(template, new String(Files.readAllBytes(source.resolve(customPath)), StandardCharsets.UTF_8));
        assertEquals(
                fallback,
                new String(Files.readAllBytes(source.resolve(EjbMojo.DEFAULT_EJBJAR)), StandardCharsets.UTF_8));
    }

    /**
     * Tests if the jar is created under EJB version 3.0 with deployment descriptor present.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testEjbComplianceVersionThreeWithDescriptor(EjbMojo mojo) throws Exception {

        final MavenProjectResourcesStub project = createTestProject("compliance-descriptor-3");
        lookupMojoWithDefaultSettings(mojo, project);

        // put this on the target dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.FALSE);
        setVariableValueToObject(mojo, "ejbVersion", "3.0");

        mojo.execute();

        assertJarCreation(project, true, false);
    }

    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testFilteringMutatesInput(EjbMojo mojo) throws Exception {
        MavenProjectResourcesStub project = createTestProject("review-filter");
        lookupMojoWithDefaultSettings(mojo, project);
        setupDefaultProject(project);
        Path descriptor = Paths.get(project.getBuild().getOutputDirectory(), "META-INF/ejb-jar.xml");
        String original = "<ejb-jar><description>@reviewValue@</description></ejb-jar>";
        Files.write(descriptor, original.getBytes(StandardCharsets.UTF_8));
        project.getProperties().setProperty("reviewValue", "first");
        setVariableValueToObject(mojo, "filterDeploymentDescriptor", true);
        mojo.execute();
        assertEquals(original, new String(Files.readAllBytes(descriptor), StandardCharsets.UTF_8));
    }

    /**
     * Tests if the jar is created under EJB version 3.0 without deployment descriptor present.
     *
     * @throws Exception if any exception occurs
     */
    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testEjbCompliance30WithoutDescriptor(EjbMojo mojo) throws Exception {
        final MavenProjectResourcesStub project = createTestProject("compliance-nodescriptor-3");
        lookupMojoWithDefaultSettings(mojo, project);

        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);

        // start creating the environment
        project.setupBuildEnvironment();

        setVariableValueToObject(mojo, "generateClient", Boolean.FALSE);
        setVariableValueToObject(mojo, "ejbVersion", "3.0");

        mojo.execute();

        assertJarCreation(project, true, false);
    }

    @Test
    void testEjb1VersionValidation() {
        assertThrows(
                MojoExecutionException.class, () -> EjbMojo.validateEjbVersion("1.1"), "MojoException is expected");
    }

    @Test
    void testEjb2VersionValidation() throws Exception {
        EjbMojo.validateEjbVersion("2.1");
    }

    @Test
    void testEjb3VersionValidation() throws Exception {
        EjbMojo.validateEjbVersion("3.2");
    }

    @Test
    void testEjb4VersionValidation() throws Exception {
        EjbMojo.validateEjbVersion("4.0");
    }

    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testExecuteFailsWhenSourceDirectoryCannotBeCreated(EjbMojo mojo) throws Exception {
        final MavenProjectResourcesStub project = createTestProject("mkdir-fail");
        lookupMojoWithDefaultSettings(mojo, project);

        File blocker = Files.createFile(tempDir.resolve("blocker")).toFile();
        File source = new File(blocker, "classes");
        setVariableValueToObject(mojo, "sourceDirectory", source);

        MojoExecutionException exception = assertThrows(MojoExecutionException.class, mojo::execute);
        assertEquals("Could not create source directory " + source.getPath(), exception.getMessage());
    }

    protected MavenProjectResourcesStub createTestProject(final String testName) throws Exception {
        // this will automatically create the isolated
        // test environment
        return new MavenProjectResourcesStub(testName);
    }

    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testExistingArtifactOverwritten(EjbMojo mojo) throws Exception {
        MavenProjectResourcesStub project = createTestProject("review-existing-artifact");
        lookupMojoWithDefaultSettings(mojo, project);
        setupDefaultProject(project);
        File artifact = new File(project.getBuild().getDirectory(), "testJar.jar");
        byte[] original = {1, 2, 3};
        Files.write(artifact.toPath(), original);
        project.getArtifact().setFile(artifact);
        assertThrows(MojoExecutionException.class, mojo::execute);
        assertArrayEquals(original, Files.readAllBytes(artifact.toPath()));
    }

    @Test
    @InjectMojo(goal = "ejb", pom = "plugin-config.xml")
    void testClientDescriptor(EjbMojo mojo) throws Exception {
        MavenProjectResourcesStub project = createTestProject("review-client-descriptor");
        lookupMojoWithDefaultSettings(mojo, project);
        setupDefaultProject(project);
        setVariableValueToObject(mojo, "generateClient", true);
        mojo.execute();
        try (JarFile jar = new JarFile(new File(project.getBuild().getDirectory(), "testJar-client.jar"))) {
            assertNull(jar.getJarEntry(EjbMojo.DEFAULT_EJBJAR), "Client includes deployment descriptor");
        }
    }

    protected void setupDefaultProject(final MavenProjectResourcesStub project) throws Exception {
        // put this on the target dir
        project.addFile("META-INF/ejb-jar.xml", MavenProjectResourcesStub.OUTPUT_FILE);
        // put this on the root dir
        project.addFile("pom.xml", MavenProjectResourcesStub.ROOT_FILE);
        // start creating the environment
        project.setupBuildEnvironment();
    }

    protected EjbMojo lookupMojoWithSettings(
            final EjbMojo mojo,
            final MavenProject project,
            List<String> clientIncludes,
            List<String> clientExcludes,
            List<String> excludes)
            throws Exception {
        setVariableValueToObject(mojo, "project", project);
        setVariableValueToObject(
                mojo, "outputDirectory", new File(project.getBuild().getDirectory()));
        setVariableValueToObject(
                mojo, "sourceDirectory", new File(project.getBuild().getOutputDirectory()));
        setVariableValueToObject(mojo, "jarName", DEFAULT_JAR_NAME);
        setVariableValueToObject(mojo, "ejbJar", EjbMojo.DEFAULT_EJBJAR);
        setVariableValueToObject(mojo, "clientExcludes", clientExcludes);
        setVariableValueToObject(mojo, "clientIncludes", clientIncludes);
        setVariableValueToObject(mojo, "excludes", excludes);
        setVariableValueToObject(mojo, "clientClassifier", EjbMojo.DEFAULT_CLIENT_CLASSIFIER);

        return mojo;
    }

    protected EjbMojo lookupMojoWithDefaultSettings(final EjbMojo mojo, final MavenProject project) throws Exception {
        return lookupMojoWithSettings(mojo, project, new LinkedList<>(), new LinkedList<>(), null);
    }

    protected void assertJarCreation(
            final MavenProject project, boolean ejbJarCreated, boolean ejbClientJarCreated, String classifier) {
        String checkedJarFile;
        String checkedClientJarFile;

        if (classifier == null) {
            checkedJarFile = project.getBuild().getDirectory() + "/" + DEFAULT_JAR_NAME + ".jar";
            checkedClientJarFile = project.getBuild().getDirectory() + "/" + DEFAULT_JAR_NAME + "-client.jar";
        } else {
            checkedJarFile = project.getBuild().getDirectory() + "/" + DEFAULT_JAR_NAME + "-" + classifier + ".jar";
            checkedClientJarFile =
                    project.getBuild().getDirectory() + "/" + DEFAULT_JAR_NAME + "-" + classifier + "-client.jar";
        }

        assertEquals(ejbJarCreated, Files.exists(Paths.get(checkedJarFile)), "Invalid value for ejb-jar creation");
        assertEquals(
                ejbClientJarCreated,
                Files.exists(Paths.get(checkedClientJarFile)),
                "Invalid value for ejb-jar client creation");
    }

    protected void assertJarCreation(final MavenProject project, boolean ejbJarCreated, boolean ejbClientJarCreated) {
        assertJarCreation(project, ejbJarCreated, ejbClientJarCreated, null);
    }

    private void doAssertJarContent(
            final MavenProject project,
            final String fileName,
            final String[] expectedFiles,
            final String[] unexpectedFiles)
            throws IOException {
        String checkedJarFile = project.getBuild().getDirectory() + "/" + fileName;
        if (expectedFiles != null) {
            final JarContentChecker inclusionChecker = new JarContentChecker();

            // set expected jar contents
            for (String expectedFile : expectedFiles) {
                inclusionChecker.addFile(new File(expectedFile));
            }
            assertTrue(inclusionChecker.isOK(new JarFile(checkedJarFile)));
        }
        if (unexpectedFiles != null) {
            // each entry has to be absent, no matter if it is a file or a directory
            try (JarFile jar = new JarFile(checkedJarFile)) {
                for (String unexpectedFile : unexpectedFiles) {
                    assertNull(jar.getEntry(unexpectedFile), "Unexpected entry in " + fileName + ": " + unexpectedFile);
                }
            }
        }
    }

    protected void assertJarContent(
            final MavenProject project, final String[] expectedFiles, final String[] unexpectedFiles)
            throws IOException {

        doAssertJarContent(project, DEFAULT_JAR_NAME + ".jar", expectedFiles, unexpectedFiles);
    }

    protected void assertClientJarContent(
            final MavenProject project, final String[] expectedFiles, final String[] unexpectedFiles)
            throws IOException {

        doAssertJarContent(project, DEFAULT_JAR_NAME + "-client.jar", expectedFiles, unexpectedFiles);
    }
}
