package lib

import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model._

import scala.collection.mutable

class RecordingS3Client(onPut: PutObjectRequest => PutObjectResponse = _ => PutObjectResponse.builder().build()) extends S3Client {
  val puts: mutable.Buffer[PutObjectRequest] = mutable.Buffer.empty
  val bodies: mutable.Buffer[String] = mutable.Buffer.empty
  var getObjectCalls = 0

  override def putObject(request: PutObjectRequest, body: RequestBody): PutObjectResponse = {
    puts += request
    bodies += scala.util.Using.resource(body.contentStreamProvider().newStream())(s => new String(s.readAllBytes()))
    onPut(request)
  }

  override def getObject(request: GetObjectRequest): software.amazon.awssdk.core.ResponseInputStream[GetObjectResponse] = {
    getObjectCalls += 1
    throw new UnsupportedOperationException("upload must not open object bodies")
  }

  override def serviceName(): String = "s3"
  override def close(): Unit = ()
}

class StubConfig(val s3Client: S3Client, val maybePrettyBaseUrl: Option[String] = None) extends Config {
  val bucketName = "test-bucket"
  val region = "eu-west-1"
  val setPublicAcl = false
  def key(fileName: String): String = s"2026/12/09/${fileName.replace(' ', '_')}"
}

object StubS3 {
  val user = com.gu.pandomainauth.model.User("Test", "User", "test.user@example.com", None)

  def s3Exception(status: Int): S3Exception = S3Exception.builder().statusCode(status).message(s"status $status").build().asInstanceOf[S3Exception]
}
