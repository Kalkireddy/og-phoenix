# stage 1: unpack the jar into layers

FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b AS extract

WORKDIR /build

# the * matches the version, so a version change doesn't break the build

COPY target/og-worker-*.jar app.jar        

RUN java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted


# stage 2: the image that runs

FROM gcr.io/distroless/java21-debian13:nonroot@sha256:249e69f52732caa6fe4d316fbad209a624ca9652f9c3f61a0dfc91105bdee0e3

WORKDIR /app

# Libraries change rarely, so they come first and stay cached. The app's own code comes last

COPY --from=extract /build/extracted/dependencies/ ./

COPY --from=extract /build/extracted/spring-boot-loader/ ./

COPY --from=extract /build/extracted/snapshot-dependencies/ ./

COPY --from=extract /build/extracted/application/ ./

USER 65532:65532

EXPOSE 8081

ENTRYPOINT [ "java", "org.springframework.boot.loader.launch.JarLauncher" ]