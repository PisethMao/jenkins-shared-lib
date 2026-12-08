@Library('my-shared-libs@master') _

pipeline {
    agent none

    environment {
        IMAGE_NAME = 'nexpress'
        CONTAINER_NAME = 'nexpress'
        PROJECT_DIR = 'NexPress'

        APP_TYPE = 'nextjs'

        VERSION = "1.0.${env.BUILD_NUMBER}"
        FULL_IMAGE_NAME = "${IMAGE_NAME}:${VERSION}"

        HOST_PORT = '3002'
        CONTAINER_PORT = '3000'

        TRIVY_IMAGE = 'aquasec/trivy:latest'
        TRIVY_SEVERITY = 'CRITICAL,HIGH,MEDIUM'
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
                            git(
                                branch: 'master',
                                url: 'https://github.com/PisethMao/NexPress.git'
                            )
                        }
                    }
                }

                stage('Build Docker Image') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            sh '''
                                pwd
                                ls -la
                                docker build -t "${FULL_IMAGE_NAME}" .
                            '''
                        }
                    }
                }

                stage('Trivy Scan Docker Image') {
                    steps {
                        sh '''
                            docker run --rm \
                                -v /var/run/docker.sock:/var/run/docker.sock \
                                -v trivy-cache:/root/.cache/ \
                                "${TRIVY_IMAGE}" image \
                                --scanners vuln \
                                --severity "${TRIVY_SEVERITY}" \
                                --ignore-unfixed \
                                --format table \
                                "${FULL_IMAGE_NAME}"
                        '''
                    }
                }

                stage('Trivy Reports') {
                    steps {
                        sh '''
                            docker run --rm \
                                -v /var/run/docker.sock:/var/run/docker.sock \
                                -v trivy-cache:/root/.cache/ \
                                -v "$PWD:/workspace" \
                                -w /workspace \
                                "${TRIVY_IMAGE}" image \
                                --scanners vuln \
                                --severity "${TRIVY_SEVERITY}" \
                                --ignore-unfixed \
                                --format json \
                                --output trivy-report.json \
                                "${FULL_IMAGE_NAME}"
                                docker run --rm \
                                -v /var/run/docker.sock:/var/run/docker.sock \
                                -v trivy-cache:/root/.cache/ \
                                -v "$PWD:/workspace" \
                                -w /workspace \
                                "${TRIVY_IMAGE}" image \
                                --scanners vuln \
                                --severity "${TRIVY_SEVERITY}" \
                                --ignore-unfixed \
                                --format template \
                                --template "@/contrib/html.tpl" \
                                --output trivy-report.html \
                                "${FULL_IMAGE_NAME}"
                        '''

                        archiveArtifacts(
                            artifacts: 'trivy-report.*',
                            allowEmptyArchive: false,
                            onlyIfSuccessful: true
                        )

                        publishHTML(
                            target: [
                                allowMissing: false,
                                alwaysLinkToLastBuild: true,
                                keepAll: true,
                                reportDir: '.',
                                reportFiles: 'trivy-report.html',
                                reportTitle: 'Trivy Report',
                                reportName: 'Trivy Report'
                            ]
                        )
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