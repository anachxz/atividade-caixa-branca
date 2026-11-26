#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build evidencias
java -version 2> evidencias/java-version.txt
java com.sun.tools.javac.Main -encoding UTF-8 -d build original/AutenticacaoLegada.java revisado/AutenticacaoRevisada.java testes/Testes.java
java -cp build Testes | tee evidencias/testes.txt
