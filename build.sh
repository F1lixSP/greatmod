#!/usr/bin/env bash
# Requiere JDK 17 y Gradle 8.1.1+ (o copia el gradlew/gradle/wrapper de cualquier MDK 1.20.1).
set -e
if [ -x ./gradlew ]; then ./gradlew build; else gradle build; fi
ls -l build/libs/
