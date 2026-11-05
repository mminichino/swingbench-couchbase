.PHONY: build test dist publish release clean help

GRADLEW := ./gradlew

help:
	@echo "Targets:"
	@echo "  build    - Compile, test, and assemble the project"
	@echo "  test     - Run unit tests"
	@echo "  dist     - Build the GitHub distribution zip (distZip)"
	@echo "  release  - Tag and publish the GitHub release without checking the latest release"
	@echo "  publish  - Publish artifacts to Maven Central"
	@echo "  clean    - Remove build outputs"

build:
	rm -rf build/
	$(GRADLEW) build

test: build
	$(GRADLEW) test

dist: clean
	$(GRADLEW) distZip

release: clean
	$(GRADLEW) test distZip jreleaserRelease

publish: clean build
	$(GRADLEW) jreleaserDeploy -PdeployMavenCentral=true

clean:
	$(GRADLEW) clean
