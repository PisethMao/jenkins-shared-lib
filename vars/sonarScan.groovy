def call(String projectName, String projectKey, String projectVersion) {
    def scannerHome = tool 'sonar-scanner'
    withSonarQubeEnv(
        credentialsId: 'SONARQUBE_TOKEN',
        installationName: 'sonar-scanner'
    ) {
        sh """
            ${scannerHome}/bin/sonar-scanner \
                -Dsonar.projectKey="${projectKey}" \
                -Dsonar.projectName="${projectName}" \
                -Dsonar.projectVersion="${projectVersion}" \
                -Dsonar.sources=src \
                -Dsonar.exclusions=node_modules/**,.next/**
        """
    }
}