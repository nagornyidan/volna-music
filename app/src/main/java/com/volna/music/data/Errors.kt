package com.volna.music.data

import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.HttpResponseException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Converts low-level network/extraction exceptions into short Russian messages. */
fun humanizeError(t: Throwable): String {
    val chain = generateSequence(t) { it.cause }.toList()
    val http = chain.firstOrNull { it is HttpResponseException }
    if (http != null) {
        val message = http.message.orEmpty()
        val code = Regex("\\b([1-5]\\d{2})\\b").find(message)?.groupValues?.get(1)?.toIntOrNull()
        when (code) {
            407 -> return "Прокси требует авторизацию (407): проверьте логин и пароль."
            401, 403 -> return "Доступ запрещён ($code). Проверьте прокси или попробуйте другой."
            404 -> return "Ничего не найдено."
            429 -> return "Слишком много запросов (429). Подождите немного и повторите."
        }
        if (code != null && code >= 500) {
            return "Сервер YouTube временно недоступен ($code). Попробуйте позже."
        }
        return "Ошибка сервера YouTube" + (if (code != null) " ($code)" else "") + ". Попробуйте ещё раз."
    }
    for (e in chain) {
        val msg = e.message.orEmpty()
        val lower = msg.lowercase()
        if (lower.contains("socks") || lower.contains("proxy") || lower.contains("authenticat")) {
            return "Ошибка прокси. Проверьте адрес, порт, логин и пароль в настройках."
        }
        when (e) {
            is UnknownHostException -> return "Не удалось найти сервер. Проверьте интернет и адрес прокси."
            is ConnectException -> return "Не удалось подключиться. Проверьте адрес и порт прокси, убедитесь, что он запущен."
            is NoRouteToHostException -> return "Нет маршрута до сервера. Проверьте прокси и подключение к сети."
            is SocketTimeoutException -> return "Превышено время ожидания. Проверьте прокси и скорость соединения."
            is SSLException -> return "Ошибка защищённого соединения. Проверьте прокси или системное время."
            is ReCaptchaException -> return "YouTube запросил проверку. Смените прокси или повторите позже."
            is ContentNotAvailableException -> return "Трек недоступен в вашем регионе."
            is SocketException -> return "Соединение прервано. Проверьте прокси и интернет."
        }
    }
    val msg = chain.firstOrNull { !it.message.isNullOrBlank() }?.message ?: ""
    return if (msg.isNotBlank()) msg.take(180) else "Неизвестная ошибка"
}
