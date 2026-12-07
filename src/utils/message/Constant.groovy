
package utils.message

class Constant {

    // Application types
    static final String NEXTJS = 'nextjs'
    static final String SPRING = 'spring'

    // Dockerfile resources
    static final String NEXTJS_DOCKERFILE =
        'docker/nextjs.Dockerfile'

    static final String SPRING_DOCKERFILE =
        'docker/spring.Dockerfile'

    static final String NGINX_CONFIG =
        'nginx/nginx.conf'

    // Docker messages
    static final String DOCKER_IMAGE_REQUIRED =
        'Docker image name is required!'

    static final String INVALID_DOCKER_TYPE =
        'Unsupported Docker build type!'

    static final String DOCKER_BUILD_SUCCESS =
        'Docker image built successfully!'

    // SonarQube configuration
    static final String SONAR_SCANNER =
        'sonar-scanner'

    static final String SONARQUBE_TOKEN =
        'SONARQUBE_TOKEN'

    static final String SONAR_CONFIG_REQUIRED =
        'SonarQube requires project key and command!'

    // Docker Hub credentials
    static final String DOCKER_HUB_CREDENTIAL =
        'DH_CREDENTIAL'
}
