import navesitas.Sprint10 as S
import com.kms.katalon.core.util.KeywordUtil

import java.nio.file.Files
import java.nio.charset.StandardCharsets

List<String> documentos = [
	'Designacion ficticia del agente residente',
	'Certificado ficticio de construccion',
	'Evidencia ficticia de cumplimiento',
	'Comprobante ficticio de pago simulado',
	'Certificado ficticio de seguridad',
	'Certificado de seguridad corregido'
]

int aprobados = 0

documentos.eachWithIndex { descripcion, indice ->

	File archivo = S.generarPdf(descripcion)

	try {

		byte[] bytes = Files.readAllBytes(
			archivo.toPath()
		)

		String cabecera = new String(
			bytes,
			0,
			5,
			StandardCharsets.US_ASCII
		)

		assert cabecera == '%PDF-'
		assert bytes.length > 100
		assert bytes.length < 10 * 1024 * 1024

		String hash = S.sha256(archivo)

		assert hash ==~ /[0-9a-f]{64}/

		KeywordUtil.logInfo(
			"S10_02_${indice + 1} APROBADO | " +
			"${descripcion} | Bytes=${bytes.length} " +
			"| SHA256=${hash}"
		)

		aprobados++

	} finally {
		archivo.delete()
	}
}

assert aprobados == documentos.size()

KeywordUtil.markPassed(
	"S10_02 aprobado: ${aprobados}/6 documentos " +
	'PDF ficticios generados y verificados.'
)

