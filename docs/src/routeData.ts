// The start page shows the project name from docs/project.json as its large title.
import { defineRouteMiddleware } from '@astrojs/starlight/route-data';
import project from '../project.json';

export const onRequest = defineRouteMiddleware((context) => {
  const { entry } = context.locals.starlightRoute;
  if (entry.id === '' && entry.data.hero) entry.data.hero.title = project.name;
});
