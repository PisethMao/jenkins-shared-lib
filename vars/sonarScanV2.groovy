def call(Map config = [:]) {
    def key = config.key
    def command = config.command
    if (!key || !command) {
        error 'SonarQube requires project key and command!'
    }
    def scannerHome = tool 'sonar-scanner'
    echo "Starting SonarQube Scan: ${key}"
    withSonarQubeEnv(
        credentialsId: 'SONARQUBE_TOKEN',
        installationName: 'sonar-scanner'
    ) {
        withEnv([
            "PATH+SONAR=${scannerHome}/bin",
            "SONAR_PROJECT_KEY=${key}"
        ]) {
            sh command
        }
    }
    echo 'SonarQube Scan completed!'
}