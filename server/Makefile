# JDK z lokálního adresáře .jdks (při více verzích se použije nejnovější),
# lze přepsat: make run JAVA_HOME=/cesta/k/jdk
GRADLE = JAVA_HOME=$(CURDIR)/.jdk $(CURDIR)/gradlew

.PHONY: assemble
assemble:
	$(GRADLE) assemble 2>&1 | tee ./logs/gradle/assemble.log;

.PHONY: run
run:
	$(GRADLE) run;

.PHONY: format
format:
	$(GRADLE) ktlintFormat;

.PHONY: check
check:
	$(GRADLE) check 2>&1 | tee ./logs/gradle/check.log;
