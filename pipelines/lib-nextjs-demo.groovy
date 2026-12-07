@Library('my-shared-libs@master') _

pipeline {
    agent none

    environment {
        IMAGE_NAME = 'nexpress'
        CONTAINER_NAME = 'nexpress'
        PROJECT_DIR = 'NexPress'

        VERSION = "1.0.${env.BUILD_NUMBER}"
        FULL_IMAGE_NAME = "${IMAGE_NAME}:${VERSION}"

        HOST_PORT = '3002'
        CONTAINER_PORT = '3000'
    }

    options {
        timeout(time: 30, unit: 'MINUTES')
        buildDiscarder(logRotator(
            numToKeepStr: '3',
            daysToKeepStr: '7'
        ))
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
    }

    stages {

        stage('Build and Push') {
            agent any

            stages {

                stage('Clean Workspace') {
                    steps {
                        deleteDir()
                    }
                }

                stage('Checkout') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            git branch: 'master',
                                url: 'https://github.com/PisethMao/NexPress.git'
                        }
                    }
                }

                stage('SonarQube Scanner') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            script {
                                sonarScan(
                                    'NexPress',
                                    'nexpress',
                                    env.VERSION
                                )
                            }
                        }
                    }
                }

                stage('SonarQube Scanner') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            script {
                                sonarScanV2(
                                    key: 'nexpress',
                                    command: '''
                                        sonar-scanner \
                                            -Dsonar.projectKey="$SONAR_PROJECT_KEY" \
                                            -Dsonar.projectName="NexPress" \
                                            -Dsonar.projectVersion="$VERSION" \
                                            -Dsonar.sources=src \
                                            -Dsonar.exclusions=node_modules/**,.next/**
                                    '''
                                )
                            }
                        }
                    }
                }

                stage('Wait for SonarQube Quality Gate') {
                    steps {
                        timeout(time: 5, unit: 'MINUTES') {
                            script {
                                def qg = waitForQualityGate()

                                if (qg.status != 'OK') {
                                    error "Quality Gate failed: ${qg.status}"
                                } else {
                                    echo "Quality Gate passed: ${qg.status}"
                                }
                            }
                        }
                    }
                }

                stage('Build') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            sh '''
                                docker build \
                                    -t "${FULL_IMAGE_NAME}" .
                            '''
                        }
                    }
                }

                stage('Push Image') {
                    steps {
                        withCredentials([
                            usernamePassword(
                                credentialsId: 'DH_CREDENTIAL',
                                usernameVariable: 'DOCKER_USERNAME',
                                passwordVariable: 'DOCKER_PASSWORD'
                            )
                        ]) {
                            sh '''
                                set +x

                                export DOCKER_CONFIG=$(mktemp -d)
                                trap 'rm -rf "$DOCKER_CONFIG"' EXIT

                                echo "$DOCKER_PASSWORD" | docker login \
                                    -u "$DOCKER_USERNAME" \
                                    --password-stdin

                                docker tag \
                                    "${FULL_IMAGE_NAME}" \
                                    "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                docker push \
                                    "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"
                            '''
                        }
                    }
                }
            }
        }

        stage('Deploy') {
            steps {
                script {

                    def userOptions = input(
                        message: 'Where do you want to deploy the application?',
                        parameters: [
                            choice(
                                choices: ['master', 'slave02'],
                                name: 'ENVIRONMENT'
                            )
                        ]
                    )

                    node("${userOptions}") {

                        stage("Deploy-${userOptions}") {

                            withCredentials([
                                usernamePassword(
                                    credentialsId: 'DH_CREDENTIAL',
                                    usernameVariable: 'DOCKER_USERNAME',
                                    passwordVariable: 'DOCKER_PASSWORD'
                                )
                            ]) {
                                sh '''
                                    set +x

                                    export DOCKER_CONFIG=$(mktemp -d)
                                    trap 'rm -rf "$DOCKER_CONFIG"' EXIT

                                    docker pull \
                                        "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}" \
                                        2>/dev/null || {
                                            echo "$DOCKER_PASSWORD" | docker login \
                                                -u "$DOCKER_USERNAME" \
                                                --password-stdin

                                            docker pull \
                                                "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"
                                        }

                                    docker rm -f "${CONTAINER_NAME}" || true

                                    docker run -d \
                                        -p "127.0.0.1:${HOST_PORT}:${CONTAINER_PORT}" \
                                        --restart unless-stopped \
                                        --name "${CONTAINER_NAME}" \
                                        "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                    docker ps

                                    curl --fail --silent --show-error \
                                        --retry 10 \
                                        --retry-connrefused \
                                        --retry-delay 2 \
                                        "http://localhost:${HOST_PORT}/" \
                                        > /dev/null
                                '''
                            }
                        }
                    }
                }
            }
        }
    }

    post {
        success {
            echo 'Pipeline completed successfully!'
        }

        failure {
            echo 'Pipeline failed!'
        }

        aborted {
            echo 'Pipeline was aborted!'
        }
    }
}