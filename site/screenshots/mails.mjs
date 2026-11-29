// Reads the mail directory of the app. If the docs instance runs with ELTERNSPRECHTAG_MAIL_ABLAGE, it
// puts every mail down as a file instead of sending it (`FileBenachrichtigungSender`): `An:`,
// `Betreff:`, an empty line, then the text. The part without file system stands here and is checked
// by plain `node --test`; waiting for a mail stands in `toolkit.mjs`.

/** Takes a stored mail apart. Without a header it is no mail of the app but an error. */
export function parseMail(content) {
	const lines = content.replaceAll('\r\n', '\n').split('\n');
	if (!lines[0]?.startsWith('An: ') || !lines[1]?.startsWith('Betreff: ') || lines[2] !== '') {
		throw new Error(`Not a mail of the app — expected are the lines "An:" and "Betreff:", then an empty line:\n${content.slice(0, 200)}`);
	}
	return {
		to: lines[0].slice('An: '.length),
		subject: lines[1].slice('Betreff: '.length),
		text: lines.slice(3).join('\n'),
	};
}

/**
 * What the page *Welche E-Mails Eltern bekommen* shows: subject and text. The address is missing — it
 * is made up in the run and tells the reader nothing.
 */
export function toTextBlock(mail) {
	return `Betreff: ${mail.subject}\n\n${mail.text}\n`;
}

/**
 * The mails that have been added since `before`, in dispatch order — the app names them such that the
 * name sorts by it. Only finished `.txt`, none that is just being written.
 */
export function newFiles(before, now) {
	return now.filter((file) => file.endsWith('.txt') && !before.includes(file)).sort();
}
