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

import java.util.jar.*

File jarFile = new File(basedir, "target/maven-it-it0017-1.0.jar")
System.out.println("Checking for existence of " + jarFile)
assert jarFile.isFile()

JarFile jar = new JarFile(jarFile)

String[] includedEntries = ["META-INF/ejb-jar.xml", "org/apache/maven/it0017/Person.class",
    "org/apache/maven/it0017/Greeter.class", "org/apache/maven/it0017/GreeterBean.class"]
for (String included : includedEntries) {
    System.out.println("Checking for existence of " + included)
    assert jar.getEntry(included) != null : "Missing " + included
}

jar.close()

File clientJarFile = new File(basedir, "target/maven-it-it0017-1.0-client.jar")
System.out.println("Checking for existence of " + clientJarFile)
assert clientJarFile.isFile()

JarFile clientJar = new JarFile(clientJarFile)

assert clientJar.getEntry("org/apache/maven/it0017/Greeter.class") != null : "Missing interface in client JAR"
for (String excluded : ["META-INF/ejb-jar.xml", "org/apache/maven/it0017/GreeterBean.class"]) {
    System.out.println("Checking for absence of " + excluded)
    assert clientJar.getEntry(excluded) == null : "Unexpected " + excluded + " in client JAR"
}

clientJar.close()

return true
