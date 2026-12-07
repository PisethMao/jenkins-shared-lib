
import utils.message.Constant

def call(Map config = [:]) {

    def image = config.image
    def type = config.type ?: Constant.NEXTJS
    def context = config.context ?: '.'

    if (!image) {
        error Constant.DOCKER_IMAGE_REQUIRED
    }

    def dockerfiles = [
        (Constant.NEXTJS): Constant.NEXTJS_DOCKERFILE,
        (Constant.SPRING): Constant.SPRING_DOCKERFILE
    ]

    def dockerfileResource = dockerfiles[type]

    if (!dockerfileResource) {
        error "${Constant.INVALID_DOCKER_TYPE}: ${type}"
    }

    echo "Application Type: ${type}"
    echo "Docker Image: ${image}"
    echo "Build Context: ${context}"
    echo "Dockerfile Resource: ${dockerfileResource}"

    dir(context) {

        def tempDir

        dir(pwd(tmp: true)) {
            tempDir = sh(
                script: 'mktemp -d "$PWD/docker-build.XXXXXX"',
                returnStdout: true
            ).trim()
        }

        try {

            dir(tempDir) {
                writeFile(
                    file: 'Dockerfile',
                    text: libraryResource(dockerfileResource)
                )
            }

            withEnv([
                "BUILD_IMAGE=${image}",
                "BUILD_DOCKERFILE=${tempDir}/Dockerfile"
            ]) {
                sh '''
                    docker build \
                        -t "$BUILD_IMAGE" \
                        -f "$BUILD_DOCKERFILE" .
                '''
            }

            echo "${Constant.DOCKER_BUILD_SUCCESS}: ${image}"

        } finally {

            dir(tempDir) {
                deleteDir()
            }
        }
    }
}
