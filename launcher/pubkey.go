package main

// licensePublicKey — публичный ключ Ed25519 (base64) для проверки ключей активации «Мухосранск клиент».
// Приватный ключ лежит в dist/keys/private.key (у владельца; в git не попадает).
// Пересоздать пару: keygen.exe init --force, затем вписать новый публичный ключ сюда
// (или собрать с -ldflags "-X main.licensePublicKey=<base64>") и пересобрать лаунчер.
var licensePublicKey = "SXnF1x/xlbP4vJLuP55d2eCqE8x8LOEwnHALj/sq2No="
