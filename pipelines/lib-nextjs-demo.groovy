
@Library('my-shared-libs@master') _

pipeline {
    agent none

    tools {
        nodejs 'node-v26'
    }

    environment {
        IMAGE_NAME = 'nexpress'
        CONTAINER_NAME = 'nexpress'
        PROJECT_DIR = 'NexPress'

        // Application type: nextjs or spring
        APP_TYPE = 'nextjs'

        VERSION = "1.0.${env.BUILD_NUMBER}"
        FULL_IMAGE_NAME = "${IMAGE_NAME}:${VERSION}"

        HOST_PORT = '3002'
        CONTAINER_PORT = '3000'
    }

    options {
        timeout(time: 120, unit: 'MINUTES')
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
                            git(
                                branch: 'master',
                                url: 'https://github.com/PisethMao/NexPress.git'
                            )
                        }
                    }
                }

                stage('OWASP Dependencies Check') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            script {
                                sh '''
                                    pwd
                                    ls -la
                                    node --version
                                    npm --version
                                '''

                                if (fileExists('package.json')) {
                                    sh 'npm install'

                                    dependenciesCheck(
                                        name: "${env.JOB_NAME}"
                                    )
                                } else {
                                    error 'package.json not found!'
                                }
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
                        script {
                            dockerBuild(
                                image: env.FULL_IMAGE_NAME,
                                type: env.APP_TYPE,
                                context: env.PROJECT_DIR
                            )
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
                                    set -e

                                    export DOCKER_CONFIG=$(mktemp -d)
                                    trap 'rm -rf "$DOCKER_CONFIG"' EXIT

                                    echo "$DOCKER_PASSWORD" | docker login \
                                        -u "$DOCKER_USERNAME" \
                                        --password-stdin

                                    docker pull \
                                        "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                    docker rm -f "${CONTAINER_NAME}" || true

                                    docker run -d \
                                        -p "127.0.0.1:${HOST_PORT}:${CONTAINER_PORT}" \
                                        --restart unless-stopped \
                                        --name "${CONTAINER_NAME}" \
                                        "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                    echo "Checking application readiness..."

                                    for attempt in $(seq 1 30); do

                                        if curl --fail --silent \
                                            --connect-timeout 2 \
                                            --max-time 5 \
                                            "http://127.0.0.1:${HOST_PORT}/" \
                                            > /dev/null 2>&1; then

                                            echo "Application is running successfully!"
                                            docker ps
                                            exit 0

                                        fi

                                        echo "Waiting for application... ($attempt/30)"
                                        sleep 2

                                    done

                                    echo "Application failed to start!"
                                    docker ps -a
                                    docker logs --tail 100 "${CONTAINER_NAME}"

                                    exit 1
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
