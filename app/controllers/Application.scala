package controllers

import java.io.EOFException
import java.util.zip.ZipException
import org.apache.pekko.stream.Materializer
import com.gu.pandomainauth.PublicSettings
import lib._
import com.gu.pandomainauth.model.User
import play.api.libs.Files.TemporaryFile
import play.api.mvc.MultipartFormData.FilePart
import play.api.mvc.{Action, AnyContent, ControllerComponents, MaxSizeExceeded, Result}
import play.api.libs.json._
import com.gu.permissions.PermissionsProvider
import lib.InteractiveZip.{INTERACTIVE_PROJECT_NAME_INPUT_NAME, INTERACTIVE_ZIP_INPUT_NAME}

import scala.util.{Failure, Success, Try}

class Application(
  s3Actions: S3Actions,
  override val publicSettings: PublicSettings,
  override val permissions: PermissionsProvider,
  override val controllerComponents: ControllerComponents
)(implicit mat: Materializer) extends PandaController {

  def index = AuthAction { request => {
      Ok(views.html.index(request.user)(request))
    }
  }

  def upload = AuthAction { request => {
      Redirect(routes.Application.index)
    }
  }

  def uploadChart = AuthAction (parse.maxLength(parse.DefaultMaxDiskLength, parse.multipartFormData)) { request =>

    request.body match {
      case Left(MaxSizeExceeded(limit)) => {
        EntityTooLarge(views.html.tooLarge(request.user, bytesToMb(limit)))
      }

      case Right(multipartForm) => {
        val uploads : Seq[S3UploadResponse] = Application.uploadParts(s3Actions, multipartForm.files, request.user, ChartsToolConfig, ChartsToolConfig.setPublicAcl)

        uploads.head match {
          case failure: S3UploadFailure => InternalServerError(Json.toJson(failure))
          case success: S3UploadSuccess => Ok(Json.toJson(success))
        }
      }
    }
  }


  private def bytesToMb (bytes: Long): Long = bytes / 1024 / 1024

  def uploadFile = AuthAction (parse.maxLength(parse.DefaultMaxDiskLength, parse.multipartFormData)) { request =>
    request.body match {
      case Left(MaxSizeExceeded(limit)) => {
        EntityTooLarge(views.html.tooLarge(request.user, bytesToMb(limit)))
      }

      case Right(multipartForm) => {
        val uploads : Seq[S3UploadResponse] = Application.uploadParts(s3Actions, multipartForm.files, request.user, S3UploadAppConfig, setPublicAcl = false)

        Ok(views.html.uploaded(request.user, uploads)(request))
      }
    }
  }

  def interactive: Action[AnyContent] = AuthAction { request =>
    Ok(views.html.interactive(request.user, None)(request))
  }

  def uploadInteractive = AuthAction (parse.maxLength(parse.DefaultMaxDiskLength, parse.multipartFormData)) { request =>

    def badRequestError(message: String) = BadRequest(views.html.interactive(request.user, Some(message))(request))

    request.body match {
      case Left(MaxSizeExceeded(limit)) =>
        EntityTooLarge(views.html.interactive(request.user, Some(s"ZIP must be smaller than ${bytesToMb(limit)} MB."))(request))
      case Right(form) =>
        val maybeProjectName = form.dataParts.get(INTERACTIVE_PROJECT_NAME_INPUT_NAME).flatMap(_.headOption).filter(_.trim.nonEmpty)
        (maybeProjectName, form.files) match {
          case (Some(projectName), Seq(file)) if file.key == INTERACTIVE_ZIP_INPUT_NAME && file.filename.toLowerCase().endsWith(".zip") =>
            try {
              Try(s3Actions.uploadInteractiveZip(file.ref.path, projectName, InteractiveUploaderConfig, controllerComponents.fileMimeTypes)) match {
                case Success(Right(published)) =>
                  Ok(views.html.uploaded(request.user, Seq(published), previewUrl = published.url)(request))
                case Success(Left(zipError)) =>
                  badRequestError(zipError.msg)
                case Failure(_: ZipException) | Failure(_: EOFException) =>
                  badRequestError("ZIP is corrupt or incomplete. Please choose a valid ZIP file.")
                case Failure(error) =>
                  logger.error("Unable to publish interactive", error)
                  InternalServerError(views.html.interactive(request.user, Some("Upload failed. Please try again; if it persists, contact the tools team."))(request))
              }
            } finally {
              file.ref.delete()
            }
          case _ => badRequestError("Choose one ZIP file containing your interactive and specify a project name.")
        }
    }
  }
}


object Application {
  // Upload straight from Play's uniquely-named temporary files and always remove them afterwards,
  // even if an upload fails part-way through
  private[controllers] def uploadParts(s3Actions: S3Actions, files: Seq[FilePart[TemporaryFile]], user: User, config: Config, setPublicAcl: Boolean): Seq[S3UploadResponse] =
    try files.map(f => s3Actions.upload(f.ref.path, f.filename, user, config, setPublicAcl))
    finally files.foreach(_.ref.delete())
}
