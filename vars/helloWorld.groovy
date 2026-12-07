def call(){
    sh """
        whoami
        curl ifconfig.me
        echo "Welcome to Jenkins Shared Library"
    """
}