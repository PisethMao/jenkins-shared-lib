pipeline {
    agent none

    environment {
        IMAGE_NAME = 'nextjs-app'
        CONTAINER_NAME = 'nextjs-app'
        PROJECT_DIR = 'Next.JS-Data-Fetching'
        VERSION = "1.0.${env.BUILD_NUMBER}"
        FULL_IMAGE_NAME = "${IMAGE_NAME}:${VERSION}"
    }

    options {
        timeout(time: 3, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '3', daysToKeepStr: '7'))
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

                stage('Sonarqube Scanner'){
                    environment {
                        scannerHome = tool 'sonar-scanner'
                    }
                    steps{
                        withSonarQubeEnv(credentialsId: 'SONARQUBE_TOKEN', installationName: 'sonar-scanner') {
                            script{
                                def projectKey = 'data-fetching-with-nextjs' 
                                def projectName = 'Data Fetching in Next.JS'
                                def projectVersion = '1.0.0' 
                                sh """
                                    ${scannerHome}/bin/sonar-scanner \
                                    -Dsonar.projectKey=${projectKey} \
                                    -Dsonar.projectName="${projectName}" \
                                    -Dsonar.projectVersion=${projectVersion} \
                                """   
                            }
                        }
                    }
                }

                stage('Wait for SonarQube Quality Gate') {
                    steps {
                        script {
                            def qg = waitForQualityGate()
                            if (qg.status != 'OK') {
                                error "Pipeline aborted due to quality gate failure: ${qg.status}"
                            }else {
                                echo "Quality gate passed: ${qg.status}"
                            }
                        }
                    }
                }

                stage('Build') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            sh 'docker build -t ${FULL_IMAGE_NAME} .'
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
                                echo "$DOCKER_PASSWORD" | docker login -u "$DOCKER_USERNAME" --password-stdin

                                docker tag "${FULL_IMAGE_NAME}" "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                docker push "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"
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
                                    echo "$DOCKER_PASSWORD" | docker login -u "$DOCKER_USERNAME" --password-stdin

                                    docker pull "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                    docker rm -f "${CONTAINER_NAME}" || true

                                    docker run -d \
                                        -p 3001:3000 \
                                        --restart unless-stopped \
                                        --name "${CONTAINER_NAME}" \
                                        "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                    docker ps
                                '''
                            }
                        }
                    }
                }
            }
        }
    }
}