@Library('my-shared-libs@master') _

pipeline {

    agent none

    environment {

        // Application configuration
        IMAGE_NAME = 'nexpress'
        CONTAINER_NAME = 'nexpress'
        PROJECT_DIR = 'NexPress'

        APP_TYPE = 'nextjs'

        // Docker image configuration
        VERSION = "1.0.${env.BUILD_NUMBER}"
        FULL_IMAGE_NAME = "${IMAGE_NAME}:${VERSION}"

        // Deployment configuration
        HOST_PORT = '3002'
        CONTAINER_PORT = '3000'

        // OWASP configuration
        ODC_REPORT_DIR = 'dependency-check-report'

        // Trivy configuration
        TRIVY_IMAGE = 'aquasec/trivy:latest'
        TRIVY_SEVERITY = 'CRITICAL,HIGH,MEDIUM'
        TRIVY_FAIL_SEVERITY = 'CRITICAL,HIGH'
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

            tools {
                nodejs 'node-v26'
            }

            stages {

                // ======================================
                // 1. Clean Workspace
                // ======================================

                stage('Clean Workspace') {
                    steps {
                        deleteDir()
                    }
                }


                // ======================================
                // 2. Checkout Source Code
                // ======================================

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


                // ======================================
                // 3. Install Dependencies
                // ======================================

                stage('Install Dependencies') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            script {

                                if (!fileExists('package.json')) {
                                    error 'package.json not found!'
                                }

                                if (!fileExists('package-lock.json')) {
                                    error 'package-lock.json not found!'
                                }

                                sh '''
                                    echo "Installing dependencies..."

                                    node --version
                                    npm --version

                                    npm ci
                                '''
                            }
                        }
                    }
                }


                // ======================================
                // 4. OWASP Dependency-Check
                // ======================================

                stage('OWASP Dependency-Check') {
                    steps {
                        dir("${PROJECT_DIR}") {
                            script {

                                dependenciesCheck(

                                    name: env.PROJECT_DIR,

                                    scanPath: '.',

                                    reportDir: env.ODC_REPORT_DIR,

                                    nvdCredentialsId: 'nvd-api-key',

                                    installation: 'OWASP-Dependency-Check',

                                    nvdValidForHours: 24,

                                    // Vulnerability thresholds
                                    failOnCritical: 1,
                                    failOnHigh: 1,

                                    // Security gate
                                    enforceGate: true,
                                    stopBuild: true,

                                    // Analyzer configuration
                                    disableYarnAudit: true,

                                    // Excluded directories
                                    scanExcludes: [
                                        '**/node_modules/**',
                                        '**/build/**',
                                        '**/dist/**',
                                        '**/.next/**',
                                        '**/coverage/**',
                                        '**/.git/**',
                                        '**/dependency-check-report/**',
                                        '**/trivy-report/**'
                                    ]
                                )

                            }
                        }
                    }
                }


                // ======================================
                // 5. SonarQube Scanner V2
                // ======================================

                stage('SonarQube Scanner V2') {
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
                                            "-Dsonar.exclusions=**/node_modules/**,**/.next/**,**/dependency-check-report/**,**/trivy-report/**,**/trivy-report.*,**/trivy-templates/**,**/coverage/**,**/dist/**,**/build/**"
                                    '''
                                )

                            }
                        }
                    }
                }


                // ======================================
                // 6. SonarQube Quality Gate
                // ======================================

                stage('Wait for SonarQube Quality Gate') {
                    steps {

                        timeout(time: 5, unit: 'MINUTES') {
                            script {

                                def qg = waitForQualityGate()

                                if (qg.status != 'OK') {
                                    error "Quality Gate failed: ${qg.status}"
                                }

                                echo "Quality Gate passed: ${qg.status}"

                            }
                        }
                    }
                }


                // ======================================
                // 7. Build Docker Image
                // ======================================

                stage('Build Image') {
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


                // ======================================
                // 8. Trivy Image Scan and Reports
                // ======================================

                stage('Trivy Image Scan and Report') {
                    steps {
                        script {

                            trivyScan(

                                image: env.FULL_IMAGE_NAME,

                                scannerImage: env.TRIVY_IMAGE,

                                severity: env.TRIVY_SEVERITY,

                                failSeverity: env.TRIVY_FAIL_SEVERITY,

                                // Enable security gate
                                enforceGate: true

                            )

                        }
                    }
                }


                // ======================================
                // 9. Push Docker Image
                // ======================================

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
                                set -e

                                echo "Authenticating with Docker Hub..."

                                export DOCKER_CONFIG=$(mktemp -d)

                                trap 'rm -rf "$DOCKER_CONFIG"' EXIT

                                printf '%s' "$DOCKER_PASSWORD" | docker login \
                                    -u "$DOCKER_USERNAME" \
                                    --password-stdin

                                echo "Tagging Docker image..."

                                docker tag \
                                    "${FULL_IMAGE_NAME}" \
                                    "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                echo "Pushing Docker image..."

                                docker push \
                                    "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"

                                echo "Docker image pushed successfully!"
                            '''

                        }
                    }
                }

            }
        }


        // ==============================================
        // 10. Manual Deployment Approval
        // ==============================================

        stage('Deploy') {
            steps {
                script {

                    def userOptions = input(

                        message: 'Where do you want to deploy the application?',

                        parameters: [
                            choice(
                                choices: ['master', 'slave02'],
                                name: 'ENVIRONMENT',
                                description: 'Select the deployment node'
                            )
                        ]

                    )


                    // ==================================
                    // 11. Deploy to Selected Node
                    // ==================================

                    node("${userOptions}") {

                        stage("Deploy-${userOptions}") {

                            echo "Deploying to node: ${userOptions}"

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

                                    echo "Authenticating with Docker Hub..."

                                    printf '%s' "$DOCKER_PASSWORD" | docker login \
                                        -u "$DOCKER_USERNAME" \
                                        --password-stdin


                                    echo "Pulling Docker image..."

                                    docker pull \
                                        "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"


                                    echo "Removing previous container..."

                                    docker rm -f "${CONTAINER_NAME}" || true


                                    echo "Starting new container..."

                                    docker run -d \
                                        -p "127.0.0.1:${HOST_PORT}:${CONTAINER_PORT}" \
                                        --restart unless-stopped \
                                        --name "${CONTAINER_NAME}" \
                                        "${DOCKER_USERNAME}/${FULL_IMAGE_NAME}"


                                    # ==============================
                                    # Application Readiness Check
                                    # ==============================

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


    // ==============================================
    // 12. Pipeline Post Actions
    // ==============================================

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

        always {
            echo "Pipeline: ${env.JOB_NAME}"
            echo "Build number: ${env.BUILD_NUMBER}"
            echo "Build result: ${currentBuild.currentResult}"
        }

    }

}