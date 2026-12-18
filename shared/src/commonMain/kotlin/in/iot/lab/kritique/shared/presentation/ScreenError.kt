package `in`.iot.lab.kritique.shared.presentation

import `in`.iot.lab.kritique.shared.network.AppError

/** Why a screen couldn't load. Each platform's design system owns the copy for each case. */
enum class ScreenError { Offline, SignedOut, Forbidden, NotFound, RateLimited, UpdateRequired, Server, Unknown }

internal fun AppError.toScreenError(): ScreenError = when (this) {
    AppError.Offline -> ScreenError.Offline
    AppError.Unauthorized -> ScreenError.SignedOut
    AppError.Forbidden -> ScreenError.Forbidden
    AppError.NotFound -> ScreenError.NotFound
    is AppError.RateLimited -> ScreenError.RateLimited
    AppError.UpdateRequired -> ScreenError.UpdateRequired
    is AppError.Server -> ScreenError.Server
    is AppError.Conflict, is AppError.Validation, is AppError.Unknown -> ScreenError.Unknown
}
